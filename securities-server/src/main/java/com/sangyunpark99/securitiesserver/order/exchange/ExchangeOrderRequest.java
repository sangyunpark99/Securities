package com.sangyunpark99.securitiesserver.order.exchange;

import com.sangyunpark99.common.OrderSide;
import com.sangyunpark99.common.OrderType;

public record ExchangeOrderRequest(
        Long orderId,
        String stockCode,
        OrderSide orderSide,
        OrderType orderType,
        Long price,
        Long quantity
) {
}
