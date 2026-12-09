package com.sangyunpark99.securitiesserver.order.controller.dto;

import com.sangyunpark99.common.OrderSide;
import com.sangyunpark99.securitiesserver.order.Order;
import com.sangyunpark99.securitiesserver.order.OrderStatus;

public record MyOrderResponse(
        Long orderId,
        String stockCode,
        OrderSide side,
        long price,
        long quantity,
        long filledQuantity,
        long remainingQuantity,
        OrderStatus status
) {

    public static MyOrderResponse from(Order order) {
        return new MyOrderResponse(order.getId(), order.getStockCode(), order.getSide(), order.getPrice(),
                order.getQuantity(), order.getFilledQuantity(), order.getRemainingQuantity(), order.getStatus());
    }
}
