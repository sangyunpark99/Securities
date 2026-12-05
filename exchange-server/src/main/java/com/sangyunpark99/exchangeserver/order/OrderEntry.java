package com.sangyunpark99.exchangeserver.order;

import com.sangyunpark99.common.OrderSide;
import com.sangyunpark99.common.OrderType;

public class OrderEntry {

    private final long orderId;
    private final OrderSide side;
    private final OrderType type;
    private final long price;
    private long remainingQuantity;
    private final long timestamp;

    public OrderEntry(long orderId, OrderSide side,  OrderType type,  long price, long remainingQuantity, long timestamp) {
        this.orderId = orderId;
        this.side = side;
        this.type = type;
        this.price = price;
        this.remainingQuantity = remainingQuantity;
        this.timestamp = timestamp;
    }

    public long getOrderId() {
        return this.orderId;
    }

    public OrderSide getSide() {
        return this.side;
    }

    public OrderType getType() {
        return this.type;
    }

    public long getPrice() {
        return this.price;
    }

    public long getRemainingQuantity() {
        return this.remainingQuantity;
    }

    public long getTimestamp() {
        return this.timestamp;
    }

    public void decreaseRemainingQuantity(long quantity) {
        if(remainingQuantity < quantity) {
            throw new IllegalArgumentException("감소 시키려는 주식 수는 남아있는 주식 수보다 작아야 합니다.");
        }

        this.remainingQuantity -= quantity;
    }
}
