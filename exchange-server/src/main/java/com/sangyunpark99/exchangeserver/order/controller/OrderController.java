package com.sangyunpark99.exchangeserver.order.controller;

import com.sangyunpark99.common.TradeEvent;
import com.sangyunpark99.exchangeserver.order.OrderCommand;
import com.sangyunpark99.exchangeserver.exception.ErrorCode;
import com.sangyunpark99.exchangeserver.exception.OrderException;
import com.sangyunpark99.exchangeserver.order.OrderRouter;
import com.sangyunpark99.exchangeserver.order.ReceivedOrderService;
import com.sangyunpark99.exchangeserver.order.controller.dto.CancelRequest;
import com.sangyunpark99.exchangeserver.order.controller.dto.InquiryResponse;
import com.sangyunpark99.exchangeserver.order.controller.dto.OrderRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.RejectedExecutionException;

@RestController
@RequestMapping("/orders")
@RequiredArgsConstructor
public class OrderController {

    private final OrderRouter orderRouter;
    private final ReceivedOrderService receivedOrderService;

    @PostMapping
    public CompletableFuture<List<TradeEvent>> order(@Valid @RequestBody OrderRequest request) {
        if (!receivedOrderService.register(request.orderId())) {
            throw new OrderException(ErrorCode.DUPLICATE_ORDER_ID);
        }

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

        CompletableFuture<List<TradeEvent>> result = orderRouter.route(command);
        if (result.isCompletedExceptionally() && result.exceptionNow() instanceof RejectedExecutionException) {
            receivedOrderService.close(request.orderId());
        }
        return result;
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
