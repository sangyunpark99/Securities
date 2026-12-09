package com.sangyunpark99.securitiesserver.notification;

import com.sangyunpark99.common.OrderSide;
import com.sangyunpark99.common.TradeEvent;
import com.sangyunpark99.securitiesserver.order.Order;

public record TradeNotification(
        Long userId,
        Long orderId,
        String stockCode,
        OrderSide side,
        long price,
        long quantity
) {

    public static TradeNotification of(Order order, TradeEvent trade) {
        return new TradeNotification(order.getAccount().getUser().getId(), order.getId(), order.getStockCode(),
                order.getSide(), trade.price(), trade.quantity());
    }
}
