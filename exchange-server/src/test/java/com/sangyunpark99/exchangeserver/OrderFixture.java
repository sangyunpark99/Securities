package com.sangyunpark99.exchangeserver;

import com.sangyunpark99.common.OrderSide;
import com.sangyunpark99.common.OrderType;
import com.sangyunpark99.exchangeserver.order.OrderCommand;

final class OrderFixture {

    static final String STOCK_CODE = "005930";

    private static final long MARKET_PRICE = 0L;

    private OrderFixture() {
    }

    static OrderCommand limitBuy(long orderId, long price, long quantity) {
        return order(orderId, OrderSide.BUY, OrderType.LIMIT, price, quantity);
    }

    static OrderCommand limitSell(long orderId, long price, long quantity) {
        return order(orderId, OrderSide.SELL, OrderType.LIMIT, price, quantity);
    }

    static OrderCommand limitBuy(String stockCode, long orderId, long price, long quantity) {
        return order(stockCode, orderId, OrderSide.BUY, OrderType.LIMIT, price, quantity);
    }

    static OrderCommand limitSell(String stockCode, long orderId, long price, long quantity) {
        return order(stockCode, orderId, OrderSide.SELL, OrderType.LIMIT, price, quantity);
    }

    static OrderCommand marketBuy(long orderId, long quantity) {
        return order(orderId, OrderSide.BUY, OrderType.MARKET, MARKET_PRICE, quantity);
    }

    static OrderCommand marketSell(long orderId, long quantity) {
        return order(orderId, OrderSide.SELL, OrderType.MARKET, MARKET_PRICE, quantity);
    }

    private static OrderCommand order(long orderId, OrderSide side, OrderType type, long price, long quantity) {
        return order(STOCK_CODE, orderId, side, type, price, quantity);
    }

    private static OrderCommand order(String stockCode, long orderId, OrderSide side, OrderType type, long price, long quantity) {
        return new OrderCommand(orderId, stockCode, side, type, price, quantity, quantity, System.currentTimeMillis());
    }
}
