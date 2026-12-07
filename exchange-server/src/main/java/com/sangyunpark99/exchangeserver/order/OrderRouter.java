package com.sangyunpark99.exchangeserver.order;

import com.sangyunpark99.common.TradeEvent;
import com.sangyunpark99.exchangeserver.exception.ErrorCode;
import com.sangyunpark99.exchangeserver.exception.OrderException;

import java.util.List;
import java.util.concurrent.CompletableFuture;

public class OrderRouter{

    private final MatchingWorker[] workers;
    private final OrderIdRegistry orderIdRegistry;

    public OrderRouter(int workerCount, int queueCapacity, OrderIdRegistry orderIdRegistry) {
        if(workerCount <= 0) {
            throw new IllegalArgumentException("워커 수는 1 이상이어야 합니다.");
        }

        if(queueCapacity <= 0) {
            throw new IllegalArgumentException("큐 크기는 1 이상이어야 합니다.");
        }

        this.orderIdRegistry = orderIdRegistry;
        this.workers = new MatchingWorker[workerCount];

        for(int i = 0; i < workerCount; i++) {
            workers[i] = new MatchingWorker("matching-worker-" + i, queueCapacity);
        }
    }

    public CompletableFuture<List<TradeEvent>> route(OrderCommand command) {
        try {
            if(!orderIdRegistry.register(command.orderId())) {
                return CompletableFuture.failedFuture(new OrderException(ErrorCode.DUPLICATE_ORDER_ID));
            }
        } catch (OrderException e) {
            return CompletableFuture.failedFuture(e);
        }

        int index = Math.floorMod(command.stockCode().hashCode(), workers.length);
        return workers[index].submit(command);
    }

    public CompletableFuture<Void> cancel(String stockCode, Long orderId) {
        int index = Math.floorMod(stockCode.hashCode(), workers.length);
        return workers[index].cancel(stockCode, orderId);
    }

    public void shutdown() {
        for(MatchingWorker worker: workers) {
            worker.shutdown();
        }
    }
}
