package com.sangyunpark99.exchangeserver.order.controller;

import com.sangyunpark99.common.TradeEvent;
import com.sangyunpark99.exchangeserver.order.OrderCommand;
import com.sangyunpark99.exchangeserver.order.OrderAcceptService;
import com.sangyunpark99.exchangeserver.order.OrderRouter;
import com.sangyunpark99.exchangeserver.order.ReceivedOrderService;
import com.sangyunpark99.exchangeserver.order.ResponseDelay;
import com.sangyunpark99.exchangeserver.order.controller.dto.CancelRequest;
import com.sangyunpark99.exchangeserver.order.controller.dto.InquiryResponse;
import com.sangyunpark99.exchangeserver.order.controller.dto.OrderRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.concurrent.CompletableFuture;

@RestController
@RequestMapping("/orders")
@RequiredArgsConstructor
public class OrderController {

    private final OrderRouter orderRouter;
    private final ReceivedOrderService receivedOrderService;
    private final OrderAcceptService orderAcceptService;
    private final ResponseDelay responseDelay;

    @PostMapping
    public CompletableFuture<List<TradeEvent>> order(@Valid @RequestBody OrderRequest request) {
        OrderCommand command = new OrderCommand(
                request.orderId(),
                request.stockCode(),
                request.orderSide(),
                request.orderType(),
                request.price(),
                request.quantity(),
                request.quantity(),
                System.currentTimeMillis()
        );

        return responseDelay.apply(orderAcceptService.accept(command));
    }

    @PostMapping("/{orderId}/inquiry")
    public InquiryResponse inquire(@PathVariable long orderId) {
        return new InquiryResponse(orderId, receivedOrderService.inquire(orderId));
    }

    @PostMapping("/cancel")
    public CompletableFuture<ResponseEntity<Void>> cancel(@Valid @RequestBody CancelRequest request) {
        return orderRouter.cancel(request.stockCode(), request.orderId())
                .thenApply(ignored -> ResponseEntity.noContent().build());
    }
}
