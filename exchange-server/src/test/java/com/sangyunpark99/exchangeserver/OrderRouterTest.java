package com.sangyunpark99.exchangeserver;

import com.sangyunpark99.common.TradeEvent;
import com.sangyunpark99.exchangeserver.exception.ErrorCode;
import com.sangyunpark99.exchangeserver.exception.OrderException;
import com.sangyunpark99.exchangeserver.order.OrderRouter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.CompletionException;
import java.util.concurrent.RejectedExecutionException;
import java.util.stream.LongStream;

import static com.sangyunpark99.exchangeserver.OrderFixture.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

class OrderRouterTest {

    private OrderRouter router;

    @AfterEach
    void tearDown() {
        if (router != null) {
            router.shutdown();
        }
    }

    @Test
    @DisplayName("워커 수가 1보다 작으면 생성할 수 없다")
    void workerCountLessThanOne_throws() {
        assertThatThrownBy(() -> new OrderRouter(0, 10, new InMemoryOrderIdRegistry()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("워커 수는 1 이상이어야 합니다.");
    }

    @Test
    @DisplayName("큐 크기가 1보다 작으면 생성할 수 없다")
    void queueCapacityLessThanOne_throws() {
        assertThatThrownBy(() -> new OrderRouter(1, 0, new InMemoryOrderIdRegistry()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("큐 크기는 1 이상이어야 합니다.");
    }

    @Test
    @Timeout(1)
    @DisplayName("같은 종목의 주문은 같은 호가창으로 가서 체결된다")
    void sameStock_matched() {
        router = new OrderRouter(4, 100, new InMemoryOrderIdRegistry());
        router.route(limitSell(1L, 10_000L, 10L)).join();

        List<TradeEvent> trades = router.route(limitBuy(2L, 10_000L, 10L)).join();

        assertThat(trades)
                .extracting(TradeEvent::buyOrderId, TradeEvent::sellOrderId, TradeEvent::quantity)
                .containsExactly(tuple(2L, 1L, 10L));
    }

    @Test
    @Timeout(1)
    @DisplayName("다른 종목의 주문끼리는 체결되지 않는다")
    void differentStocks_notMatched() {
        router = new OrderRouter(4, 100, new InMemoryOrderIdRegistry());
        router.route(limitSell("005930", 1L, 10_000L, 10L)).join();

        List<TradeEvent> trades = router.route(limitBuy("000660", 2L, 10_000L, 10L)).join();

        assertThat(trades).isEmpty();
    }

    @Test
    @Timeout(1)
    @DisplayName("hashCode가 음수인 종목 코드도 워커를 찾아 처리된다")
    void negativeHashCode_routed() {
        router = new OrderRouter(4, 100, new InMemoryOrderIdRegistry());
        String stockCode = "KR7000660001";
        assertThat(stockCode.hashCode()).isNegative();
        router.route(limitSell(stockCode, 1L, 10_000L, 10L)).join();

        List<TradeEvent> trades = router.route(limitBuy(stockCode, 2L, 10_000L, 10L)).join();

        assertThat(trades)
                .extracting(TradeEvent::stockCode, TradeEvent::quantity)
                .containsExactly(tuple(stockCode, 10L));
    }

    @Test
    @Timeout(1)
    @DisplayName("같은 종목의 주문을 기다리지 않고 연속으로 보내도 보낸 순서대로 체결된다")
    void routeWithoutWaiting_processedInOrder() {
        router = new OrderRouter(4, 100, new InMemoryOrderIdRegistry());
        for (long orderId = 1L; orderId <= 50L; orderId++) {
            router.route(limitSell(orderId, 10_000L, 1L));
        }

        List<TradeEvent> trades = router.route(limitBuy(100L, 10_000L, 50L)).join();

        assertThat(trades)
                .extracting(TradeEvent::sellOrderId)
                .containsExactlyElementsOf(LongStream.rangeClosed(1L, 50L).boxed().toList());
    }

    @Test
    @DisplayName("종료된 뒤 주문을 보내면 RejectedExecutionException으로 바로 완료된다")
    void routeAfterShutdown_rejected() {
        router = new OrderRouter(4, 100, new InMemoryOrderIdRegistry());
        router.shutdown();

        CompletableFuture<List<TradeEvent>> future = router.route(limitBuy(1L, 10_000L, 10L));

        assertThat(future.isCompletedExceptionally()).isTrue();
        assertThatThrownBy(future::join)
                .isInstanceOf(CompletionException.class)
                .hasCauseInstanceOf(RejectedExecutionException.class);
    }

    @Test
    @Timeout(1)
    @DisplayName("취소는 주문과 같은 워커의 같은 호가창으로 가서 처리된다")
    void cancel_routedToSameWorkerAsOrder() {
        router = new OrderRouter(4, 100, new InMemoryOrderIdRegistry());
        List<String> stockCodes = List.of("005930", "000660", "035420", "035720", "KR7000660001");
        for (int i = 0; i < stockCodes.size(); i++) {
            router.route(limitBuy(stockCodes.get(i), i + 1L, 10_000L, 10L)).join();
        }

        for (int i = 0; i < stockCodes.size(); i++) {
            router.cancel(stockCodes.get(i), i + 1L).join();
        }

        for (int i = 0; i < stockCodes.size(); i++) {
            assertThat(router.route(limitSell(stockCodes.get(i), 100L + i, 10_000L, 10L)).join()).isEmpty();
        }
    }

    @Test
    @Timeout(1)
    @DisplayName("같은 주문 번호로 다시 주문하면 DUPLICATE_ORDER_ID로 거부되고 호가창에 들어가지 않는다")
    void sameOrderIdTwice_secondRejected() {
        router = new OrderRouter(4, 100, new InMemoryOrderIdRegistry());
        router.route(limitBuy(1L, 10_000L, 10L)).join();

        CompletableFuture<List<TradeEvent>> duplicate = router.route(limitBuy(1L, 10_000L, 10L));

        assertDuplicate(duplicate);
        assertThat(router.route(limitSell(2L, 10_000L, 20L)).join())
                .extracting(TradeEvent::quantity)
                .containsExactly(10L);
    }

    @Test
    @Timeout(1)
    @DisplayName("이미 전량 체결된 주문 번호로 다시 주문해도 거부된다")
    void filledOrderIdReused_rejected() {
        router = new OrderRouter(4, 100, new InMemoryOrderIdRegistry());
        router.route(limitSell(1L, 10_000L, 10L)).join();
        router.route(limitBuy(2L, 10_000L, 10L)).join();

        assertDuplicate(router.route(limitBuy(2L, 10_000L, 10L)));
    }

    @Test
    @Timeout(1)
    @DisplayName("다른 종목으로 보내도 같은 주문 번호면 거부된다")
    void sameOrderIdOnDifferentStock_rejected() {
        router = new OrderRouter(4, 100, new InMemoryOrderIdRegistry());
        router.route(limitBuy("005930", 1L, 10_000L, 10L)).join();

        assertDuplicate(router.route(limitBuy("000660", 1L, 10_000L, 10L)));
    }

    @Test
    @Timeout(5)
    @DisplayName("같은 주문 번호가 동시에 여러 번 들어와도 하나만 처리된다")
    void sameOrderIdConcurrently_onlyOneAccepted() throws Exception {
        router = new OrderRouter(4, 100, new InMemoryOrderIdRegistry());
        int threads = 10;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<CompletableFuture<List<TradeEvent>>>> submitted = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            submitted.add(executor.submit(() -> {
                start.await();
                return router.route(limitBuy(1L, 10_000L, 10L));
            }));
        }

        start.countDown();
        int accepted = 0;
        int duplicated = 0;
        for (Future<CompletableFuture<List<TradeEvent>>> future : submitted) {
            try {
                future.get().join();
                accepted++;
            } catch (CompletionException e) {
                assertThat(e.getCause()).isInstanceOfSatisfying(OrderException.class,
                        cause -> assertThat(cause.getErrorCode()).isEqualTo(ErrorCode.DUPLICATE_ORDER_ID));
                duplicated++;
            }
        }
        executor.shutdown();

        assertThat(accepted).isEqualTo(1);
        assertThat(duplicated).isEqualTo(threads - 1);
        assertThat(router.route(limitSell(2L, 10_000L, 100L)).join())
                .extracting(TradeEvent::quantity)
                .containsExactly(10L);
    }

    @Test
    @DisplayName("주문 번호를 저장하지 못하면 ORDER_STORAGE_FAILED로 완료되고 호가창에 들어가지 않는다")
    void storageFailure_failedFuture() {
        router = new OrderRouter(4, 100, orderId -> {
            throw new OrderException(ErrorCode.ORDER_STORAGE_FAILED);
        });

        CompletableFuture<List<TradeEvent>> future = router.route(limitBuy(1L, 10_000L, 10L));

        assertThat(future.isCompletedExceptionally()).isTrue();
        assertThatThrownBy(future::join)
                .isInstanceOf(CompletionException.class)
                .cause()
                .isInstanceOfSatisfying(OrderException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.ORDER_STORAGE_FAILED));
    }

    private static void assertDuplicate(CompletableFuture<List<TradeEvent>> future) {
        assertThatThrownBy(future::join)
                .isInstanceOf(CompletionException.class)
                .cause()
                .isInstanceOfSatisfying(OrderException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.DUPLICATE_ORDER_ID));
    }
}
