package com.sangyunpark99.exchangeserver.order;

import com.sangyunpark99.common.TradeEvent;
import com.sangyunpark99.exchangeserver.exception.ErrorCode;
import com.sangyunpark99.exchangeserver.exception.OrderException;

import java.util.HashMap;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;

public class MatchingWorker {

    private final String name;
    private final ThreadPoolExecutor executor;
    private final HashMap<String, OrderBook> books = new HashMap<>();
    private final AtomicLong rejectedCount = new AtomicLong();

    public MatchingWorker(String name, int queueCapacity) {
        this.name = name;
        this.executor = new ThreadPoolExecutor(1, 1,
                0L,
                TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(queueCapacity),
                runnable -> new Thread(runnable, name),
                new ThreadPoolExecutor.AbortPolicy()
        );
    }

    public String name() {
        return name;
    }

    public int queueSize() {
        return executor.getQueue().size();
    }

    public long rejectedCount() {
        return rejectedCount.get();
    }

    public CompletableFuture<List<TradeEvent>> submit(OrderCommand orderCommand) {
        CompletableFuture<List<TradeEvent>> result = new CompletableFuture<>();

        try {
            executor.execute(() -> {
                try {
                    OrderBook book = books.computeIfAbsent(orderCommand.stockCode(), code -> new OrderBook());
                    result.complete(book.order(orderCommand));
                } catch (Exception e) {
                    result.completeExceptionally(e);
                }
            });
        } catch (RejectedExecutionException e) {
            rejectedCount.incrementAndGet();
            result.completeExceptionally(e);
        }

        return result;
    }

    public CompletableFuture<Void> cancel(String stockCode, Long orderId) {
        CompletableFuture<Void> result = new CompletableFuture<>();

        try {
            executor.execute(() -> {
                try {
                    OrderBook book = books.get(stockCode);
                    if(book == null) {
                        throw new OrderException(ErrorCode.ORDER_NOT_FOUND);
                    }

                    book.cancel(orderId);
                    result.complete(null);
                } catch (Exception e) {
                    result.completeExceptionally(e);
                }
            });
        } catch (RejectedExecutionException e) {
            result.completeExceptionally(e);
        }

        return result;
    }

    public void shutdown() {
        executor.shutdown();
    }
}