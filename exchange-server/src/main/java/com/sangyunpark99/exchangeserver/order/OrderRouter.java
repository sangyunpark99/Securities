package com.sangyunpark99.exchangeserver.order;

import com.sangyunpark99.common.OrderBookUpdate;
import com.sangyunpark99.common.TradeEvent;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

public class OrderRouter{

    private final MatchingWorker[] workers;

    public OrderRouter(int workerCount, int queueCapacity) {
        this(workerCount, queueCapacity, update -> {});
    }

    public OrderRouter(int workerCount, int queueCapacity, Consumer<OrderBookUpdate> updateListener) {
        if(workerCount <= 0) {
            throw new IllegalArgumentException("워커 수는 1 이상이어야 합니다.");
        }

        if(queueCapacity <= 0) {
            throw new IllegalArgumentException("큐 크기는 1 이상이어야 합니다.");
        }

        this.workers = new MatchingWorker[workerCount];

        for(int i = 0; i < workerCount; i++) {
            workers[i] = new MatchingWorker("matching-worker-" + i, queueCapacity, updateListener);
        }
    }

    public CompletableFuture<List<TradeEvent>> route(OrderCommand command) {
        int index = Math.floorMod(command.stockCode().hashCode(), workers.length);
        return workers[index].submit(command);
    }

    public CompletableFuture<Void> cancel(String stockCode, Long orderId) {
        int index = Math.floorMod(stockCode.hashCode(), workers.length);
        return workers[index].cancel(stockCode, orderId);
    }

    public List<MatchingWorker> workers() {
        return List.of(workers);
    }

    public void shutdown() {
        for(MatchingWorker worker: workers) {
            worker.shutdown();
        }
    }
}
