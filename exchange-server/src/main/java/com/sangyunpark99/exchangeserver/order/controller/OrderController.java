package com.sangyunpark99.exchangeserver.order.controller;

import com.sangyunpark99.common.TradeEvent;
import com.sangyunpark99.exchangeserver.order.OrderCommand;
import com.sangyunpark99.exchangeserver.order.OrderRouter;
import com.sangyunpark99.exchangeserver.order.controller.dto.OrderRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicLong;

@RestController
@RequiredArgsConstructor
public class OrderController {

    private final OrderRouter orderRouter;
    private final AtomicLong orderIdGenerator = new AtomicLong();

    @PostMapping("/orders")
    public CompletableFuture<List<TradeEvent>> order(@Valid @RequestBody OrderRequest request) {

        OrderCommand command = new OrderCommand(
                orderIdGenerator.incrementAndGet(),
                request.stockCode(),
                request.orderSide(),
                request.orderType(),
                request.price(),
                request.quantity(),
                request.quantity(),
                System.currentTimeMillis()
        );

        return orderRouter.route(command);
    }
}
