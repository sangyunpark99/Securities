package com.sangyunpark99.securitiesserver.order.controller;

import com.sangyunpark99.securitiesserver.auth.JwtAuthenticationFilter;
import com.sangyunpark99.securitiesserver.order.OrderService;
import com.sangyunpark99.securitiesserver.order.OrderService.OrderResult;
import com.sangyunpark99.securitiesserver.order.controller.dto.MyOrderResponse;
import com.sangyunpark99.securitiesserver.order.controller.dto.OrderResponse;
import com.sangyunpark99.securitiesserver.order.controller.dto.PlaceOrderRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequiredArgsConstructor
public class OrderController {

    private final OrderService orderService;

    @PostMapping("/orders")
    @ResponseStatus(HttpStatus.CREATED)
    public OrderResponse placeOrder(@RequestAttribute(JwtAuthenticationFilter.USER_ID_ATTRIBUTE) Long userId,
                                    @Valid @RequestBody PlaceOrderRequest request) {
        OrderResult result = orderService.placeOrder(userId, request.stockCode(), request.orderSide(),
                request.price(), request.quantity());
        return new OrderResponse(result.orderId(), result.status(), result.filledQuantity(), result.remainingQuantity());
    }

    @GetMapping("/orders/me")
    public List<MyOrderResponse> myOrders(@RequestAttribute(JwtAuthenticationFilter.USER_ID_ATTRIBUTE) Long userId) {
        return orderService.findMyOrders(userId).stream()
                .map(MyOrderResponse::from)
                .toList();
    }
}
