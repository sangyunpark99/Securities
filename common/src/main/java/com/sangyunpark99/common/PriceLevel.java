package com.sangyunpark99.common;

public record PriceLevel(
        OrderSide side,
        long price,
        long quantity
) {
}
