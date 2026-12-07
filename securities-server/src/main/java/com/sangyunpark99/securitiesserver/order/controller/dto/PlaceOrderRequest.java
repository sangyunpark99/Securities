package com.sangyunpark99.securitiesserver.order.controller.dto;

import com.sangyunpark99.common.OrderSide;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record PlaceOrderRequest(
        @NotBlank
        String stockCode,

        @NotNull
        OrderSide orderSide,

        @NotNull @Positive
        Long price,

        @NotNull @Positive
        Long quantity
) {
}
