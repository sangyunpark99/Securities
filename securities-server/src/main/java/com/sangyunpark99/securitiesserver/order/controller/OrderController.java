package com.sangyunpark99.securitiesserver.order.controller;

import com.sangyunpark99.securitiesserver.order.OrderService;
import com.sangyunpark99.securitiesserver.order.OrderService.OrderResult;
import com.sangyunpark99.securitiesserver.order.controller.dto.OrderResponse;
import com.sangyunpark99.securitiesserver.order.controller.dto.PlaceOrderRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class OrderController {

    private final OrderService orderService;

    @PostMapping("/accounts/{accountId}/orders")
    @ResponseStatus(HttpStatus.CREATED)
    public OrderResponse placeOrder(@PathVariable Long accountId, @Valid @RequestBody PlaceOrderRequest request) {
        OrderResult result = orderService.placeOrder(accountId, request.stockCode(), request.orderSide(),
                request.orderType(), request.price(), request.quantity());
        return new OrderResponse(result.orderId(), result.status(), result.filledQuantity(), result.remainingQuantity());
    }
}
