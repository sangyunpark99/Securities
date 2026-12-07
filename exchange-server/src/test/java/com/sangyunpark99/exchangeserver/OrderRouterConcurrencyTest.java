package com.sangyunpark99.exchangeserver;

import com.sangyunpark99.common.OrderSide;
import com.sangyunpark99.common.TradeEvent;
import com.sangyunpark99.exchangeserver.order.OrderCommand;
import com.sangyunpark99.exchangeserver.order.OrderRouter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import static com.sangyunpark99.exchangeserver.OrderFixture.*;
import static org.assertj.core.api.Assertions.assertThat;

class OrderRouterConcurrencyTest {

    private static final int THREAD_COUNT = 8;
    private static final int ORDERS_PER_THREAD = 100;

    private OrderRouter router;
    private ExecutorService requestThreads;
    private final ConcurrentLinkedQueue<OrderCommand> sentOrders = new ConcurrentLinkedQueue<>();

    @AfterEach
    void tearDown() {
        if (router != null) {
            router.shutdown();
        }
        if (requestThreads != null) {
            requestThreads.shutdownNow();
        }
    }

    @Test
    @Timeout(5)
    @DisplayName("여러 스레드가 같은 종목에 동시에 주문해도 모든 수량이 정확히 한 번씩 체결된다")
    void concurrentOrdersOnSameStock_allQuantityMatchedOnce() throws Exception {
        router = new OrderRouter(4, 10_000, new InMemoryOrderIdRegistry());
        AtomicLong orderIdGenerator = new AtomicLong();

        List<CompletableFuture<List<TradeEvent>>> futures = sendConcurrently(threadIndex -> {
            boolean buyer = threadIndex % 2 == 0;
            long orderId = orderIdGenerator.incrementAndGet() * 2 + (buyer ? 1 : 0);
            return buyer ? limitBuy(orderId, 10_000L, 1L) : limitSell(orderId, 10_000L, 1L);
        });

        List<TradeEvent> trades = joinAll(futures);

        long totalOrders = (long) THREAD_COUNT * ORDERS_PER_THREAD;
        assertThat(trades.stream().mapToLong(TradeEvent::quantity).sum()).isEqualTo(totalOrders / 2);
        assertThat(trades.stream().allMatch(trade -> trade.buyOrderId() % 2 == 1)).isTrue();
        assertThat(trades.stream().allMatch(trade -> trade.sellOrderId() % 2 == 0)).isTrue();
        assertThat(distinctCount(trades.stream().map(TradeEvent::buyOrderId).toList())).isEqualTo(trades.size());
        assertThat(distinctCount(trades.stream().map(TradeEvent::sellOrderId).toList())).isEqualTo(trades.size());
        assertThat(router.route(marketBuy(-1L, 1L)).join()).isEmpty();
        assertThat(router.route(marketSell(-2L, 1L)).join()).isEmpty();
    }

    @Test
    @Timeout(5)
    @DisplayName("여러 종목 주문이 동시에 섞여 들어와도 종목별로 따로 체결된다")
    void concurrentOrdersOnManyStocks_matchedPerStock() throws Exception {
        router = new OrderRouter(4, 10_000, new InMemoryOrderIdRegistry());
        List<String> stockCodes = List.of("005930", "000660", "035420", "035720");
        AtomicLong orderIdGenerator = new AtomicLong();

        List<CompletableFuture<List<TradeEvent>>> futures = sendConcurrently(threadIndex -> {
            long sequence = orderIdGenerator.incrementAndGet();
            String stockCode = stockCodes.get((int) (sequence % stockCodes.size()));
            boolean buyer = threadIndex % 2 == 0;
            long orderId = sequence * 2 + (buyer ? 1 : 0);
            return buyer ? limitBuy(stockCode, orderId, 10_000L, 1L) : limitSell(stockCode, orderId, 10_000L, 1L);
        });

        List<TradeEvent> trades = joinAll(futures);

        for (String stockCode : stockCodes) {
            long buyCount = sentOrders.stream().filter(order -> order.stockCode().equals(stockCode) && order.orderSide() == OrderSide.BUY).count();
            long sellCount = sentOrders.stream().filter(order -> order.stockCode().equals(stockCode) && order.orderSide() == OrderSide.SELL).count();
            long tradedQuantity = trades.stream().filter(trade -> trade.stockCode().equals(stockCode)).mapToLong(TradeEvent::quantity).sum();
            assertThat(tradedQuantity).isEqualTo(Math.min(buyCount, sellCount));
        }
        for (TradeEvent trade : trades) {
            assertThat(stockCodeOf(trade.buyOrderId(), stockCodes)).isEqualTo(trade.stockCode());
            assertThat(stockCodeOf(trade.sellOrderId(), stockCodes)).isEqualTo(trade.stockCode());
        }
    }

    @Test
    @Timeout(5)
    @DisplayName("큐가 가득 차 거부된 주문은 예외로 완료되고 호가창에 들어가지 않는다")
    void queueFull_rejectedOrdersNotRested() {
        router = new OrderRouter(1, 1, new InMemoryOrderIdRegistry());
        int totalOrders = 10_000;
        List<CompletableFuture<List<TradeEvent>>> futures = new ArrayList<>();

        for (int i = 1; i <= totalOrders; i++) {
            futures.add(router.route(limitBuy(i, i, 1L)));
        }

        int accepted = 0;
        int rejected = 0;
        for (CompletableFuture<List<TradeEvent>> future : futures) {
            try {
                future.join();
                accepted++;
            } catch (CompletionException e) {
                assertThat(e.getCause()).isInstanceOf(RejectedExecutionException.class);
                rejected++;
            }
        }

        assertThat(accepted + rejected).isEqualTo(totalOrders);
        assertThat(router.route(marketSell(-1L, totalOrders)).join()).hasSize(accepted);
    }

    private List<CompletableFuture<List<TradeEvent>>> sendConcurrently(OrderFactory orderFactory) throws InterruptedException {
        requestThreads = Executors.newFixedThreadPool(THREAD_COUNT);
        ConcurrentLinkedQueue<CompletableFuture<List<TradeEvent>>> futures = new ConcurrentLinkedQueue<>();
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(THREAD_COUNT);

        for (int thread = 0; thread < THREAD_COUNT; thread++) {
            int threadIndex = thread;
            requestThreads.execute(() -> {
                try {
                    start.await();
                    for (int i = 0; i < ORDERS_PER_THREAD; i++) {
                        OrderCommand order = orderFactory.create(threadIndex);
                        sentOrders.add(order);
                        futures.add(router.route(order));
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    done.countDown();
                }
            });
        }

        start.countDown();
        done.await(3, TimeUnit.SECONDS);
        return new ArrayList<>(futures);
    }

    private static List<TradeEvent> joinAll(List<CompletableFuture<List<TradeEvent>>> futures) {
        assertThat(futures).hasSize(THREAD_COUNT * ORDERS_PER_THREAD);
        List<TradeEvent> trades = new ArrayList<>();
        for (CompletableFuture<List<TradeEvent>> future : futures) {
            trades.addAll(future.join());
        }
        return trades;
    }

    private static int distinctCount(List<Long> orderIds) {
        Set<Long> distinct = new HashSet<>(orderIds);
        return distinct.size();
    }

    private static String stockCodeOf(long orderId, List<String> stockCodes) {
        long sequence = orderId / 2;
        return stockCodes.get((int) (sequence % stockCodes.size()));
    }

    @FunctionalInterface
    private interface OrderFactory {
        OrderCommand create(int threadIndex);
    }
}
