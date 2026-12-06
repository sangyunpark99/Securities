package com.sangyunpark99.exchangeserver.order.controller.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record CancelRequest(
        @NotNull @Positive
        Long orderId,

        @NotBlank
        String stockCode
) {
}
