package com.sangyunpark99.exchangeserver;

import com.sangyunpark99.common.OrderSide;
import com.sangyunpark99.common.OrderType;

public record OrderCommand(
        long orderId,
        String stockCode,
        OrderSide orderSide,
        OrderType orderType,
        long price,
        long quantity,
        long remainingQuantity,
        long timestamp
) {
}
