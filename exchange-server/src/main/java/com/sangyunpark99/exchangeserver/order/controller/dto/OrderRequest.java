package com.sangyunpark99.exchangeserver.order.controller.dto;

import com.sangyunpark99.common.OrderSide;
import com.sangyunpark99.common.OrderType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

public record OrderRequest(
        @NotNull @Positive
        Long orderId,

        @NotBlank
        String stockCode,

        @NotNull
        OrderSide orderSide,

        @NotNull
        OrderType orderType,

        @NotNull @PositiveOrZero
        Long price,

        @NotNull @Positive
        Long quantity
) {
}
