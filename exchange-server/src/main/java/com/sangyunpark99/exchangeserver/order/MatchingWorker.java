package com.sangyunpark99.exchangeserver.order;

import com.sangyunpark99.common.TradeEvent;

import java.util.HashMap;
import java.util.List;
import java.util.concurrent.*;

public class MatchingWorker {

    private final ThreadPoolExecutor executor;
    private final HashMap<String, OrderBook> books = new HashMap<>();

    public MatchingWorker(String name, int queueCapacity) {
        this.executor = new ThreadPoolExecutor(1, 1,
                0L,
                TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(queueCapacity),
                runnable -> new Thread(runnable, name),
                new ThreadPoolExecutor.AbortPolicy()
        );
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
            result.completeExceptionally(e);
        }

        return result;
    }

    public void shutdown() {
        executor.shutdown();
    }
}