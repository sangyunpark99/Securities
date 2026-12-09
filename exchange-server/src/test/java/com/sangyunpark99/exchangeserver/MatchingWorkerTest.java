package com.sangyunpark99.exchangeserver;

import com.sangyunpark99.common.OrderBookUpdate;
import com.sangyunpark99.common.OrderSide;
import com.sangyunpark99.common.OrderType;
import com.sangyunpark99.common.PriceLevel;
import com.sangyunpark99.common.TradeEvent;
import com.sangyunpark99.exchangeserver.order.MatchingWorker;
import com.sangyunpark99.exchangeserver.order.OrderCommand;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.RejectedExecutionException;
import java.util.stream.LongStream;

import static com.sangyunpark99.exchangeserver.OrderFixture.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

class MatchingWorkerTest {

    private MatchingWorker worker;

    @BeforeEach
    void setUp() {
        worker = new MatchingWorker("test-worker", 100);
    }

    @AfterEach
    void tearDown() {
        worker.shutdown();
    }

    @Test
    @Timeout(1)
    @DisplayName("제출한 주문의 체결 결과로 CompletableFuture가 완료된다")
    void submit_completesWithTrades() {
        worker.submit(limitSell(1L, 10_000L, 10L)).join();

        List<TradeEvent> trades = worker.submit(limitBuy(2L, 10_000L, 10L)).join();

        assertThat(trades)
                .extracting(TradeEvent::buyOrderId, TradeEvent::sellOrderId, TradeEvent::quantity)
                .containsExactly(tuple(2L, 1L, 10L));
    }

    @Test
    @Timeout(1)
    @DisplayName("호가가 바뀌면 체결 결과를 돌려주기 전에 증분을 리스너에 넘긴다")
    void submit_publishesUpdateBeforeCompleting() {
        List<OrderBookUpdate> updates = new CopyOnWriteArrayList<>();
        MatchingWorker listened = new MatchingWorker("listened-worker", 100, updates::add);

        try {
            listened.submit(limitSell(1L, 10_000L, 10L)).join();
            listened.submit(limitBuy(2L, 10_000L, 4L)).join();
        } finally {
            listened.shutdown();
        }

        assertThat(updates)
                .extracting(OrderBookUpdate::seq, OrderBookUpdate::changes)
                .containsExactly(
                        tuple(1L, List.of(new PriceLevel(OrderSide.SELL, 10_000L, 10L))),
                        tuple(2L, List.of(new PriceLevel(OrderSide.SELL, 10_000L, 6L))));
    }

    @Test
    @Timeout(1)
    @DisplayName("결과를 기다리지 않고 연속으로 제출해도 제출한 순서대로 처리된다")
    void submitWithoutWaiting_processedInOrder() {
        for (long orderId = 1L; orderId <= 50L; orderId++) {
            worker.submit(limitSell(orderId, 10_000L, 1L));
        }

        List<TradeEvent> trades = worker.submit(limitBuy(100L, 10_000L, 50L)).join();

        assertThat(trades)
                .extracting(TradeEvent::sellOrderId)
                .containsExactlyElementsOf(LongStream.rangeClosed(1L, 50L).boxed().toList());
    }

    @Test
    @Timeout(1)
    @DisplayName("종목마다 호가창이 따로 있어 다른 종목의 주문끼리는 체결되지 않는다")
    void differentStocks_notMatched() {
        worker.submit(limitSell("005930", 1L, 10_000L, 10L)).join();

        List<TradeEvent> trades = worker.submit(limitBuy("000660", 2L, 10_000L, 10L)).join();

        assertThat(trades).isEmpty();
    }

    @Test
    @Timeout(1)
    @DisplayName("매칭 중 예외가 나면 CompletableFuture가 그 예외로 완료된다")
    void matchingThrows_completesExceptionally() {
        worker.submit(limitBuy(1L, 10_000L, 10L)).join();
        OrderCommand noSide = new OrderCommand(2L, STOCK_CODE, null, OrderType.MARKET, 0L, 10L, 10L, System.currentTimeMillis());

        CompletableFuture<List<TradeEvent>> future = worker.submit(noSide);

        assertThatThrownBy(future::join)
                .isInstanceOf(CompletionException.class)
                .hasCauseInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @Timeout(1)
    @DisplayName("매칭 중 예외가 나도 워커는 다음 주문을 계속 처리한다")
    void afterException_keepsProcessing() {
        worker.submit(limitBuy(1L, 10_000L, 10L)).join();
        OrderCommand noSide = new OrderCommand(2L, STOCK_CODE, null, OrderType.MARKET, 0L, 10L, 10L, System.currentTimeMillis());
        worker.submit(noSide).exceptionally(e -> List.of()).join();

        worker.submit(limitSell("000660", 3L, 10_000L, 10L)).join();
        List<TradeEvent> trades = worker.submit(limitBuy("000660", 4L, 10_000L, 10L)).join();

        assertThat(trades)
                .extracting(TradeEvent::buyOrderId, TradeEvent::sellOrderId)
                .containsExactly(tuple(4L, 3L));
    }

    @Test
    @DisplayName("종료된 뒤 제출하면 RejectedExecutionException으로 바로 완료된다")
    void submitAfterShutdown_rejected() {
        worker.shutdown();

        CompletableFuture<List<TradeEvent>> future = worker.submit(limitBuy(1L, 10_000L, 10L));

        assertThat(future.isCompletedExceptionally()).isTrue();
        assertThatThrownBy(future::join)
                .isInstanceOf(CompletionException.class)
                .hasCauseInstanceOf(RejectedExecutionException.class);
    }
}
