package com.sangyunpark99.exchangeserver;

import com.sangyunpark99.common.OrderSide;
import com.sangyunpark99.common.OrderType;
import com.sangyunpark99.common.TradeEvent;

import java.util.*;

public class OrderBook {

    private final TreeMap<Long, ArrayDeque<OrderEntry>> bids = new TreeMap<>(Comparator.reverseOrder()); // 매수 호가
    private final TreeMap<Long, ArrayDeque<OrderEntry>> asks = new TreeMap<>(); // 매도 호가
    private final HashMap<Long, OrderEntry> orderIndex = new HashMap<>();

    public List<TradeEvent> order(OrderCommand orderCommand) {

        OrderType orderType = orderCommand.orderType();
        OrderSide orderSide = orderCommand.orderSide();

        if (orderType == OrderType.LIMIT) {
            if (orderSide == OrderSide.BUY) {
                return limitBuy(orderCommand);
            }

            if(orderSide == OrderSide.SELL) {
                return limitSell(orderCommand);
            }
        }

        return new ArrayList<>();
    }

    private List<TradeEvent> limitBuy(OrderCommand orderCommand) {
        long orderPrice = orderCommand.price();
        long orderId = orderCommand.orderId();
        OrderType orderType = orderCommand.orderType();
        OrderSide orderSide = orderCommand.orderSide();
        long remainingQuantity = orderCommand.quantity();
        String stockCode = orderCommand.stockCode();

        List<TradeEvent> tradeEvents = new ArrayList<>();

        while (!asks.isEmpty() && remainingQuantity > 0) {

            Map.Entry<Long, ArrayDeque<OrderEntry>> askMapEntry = asks.firstEntry();
            ArrayDeque<OrderEntry> ask = askMapEntry.getValue();
            long askEntryPrice = askMapEntry.getKey();

            if (orderPrice < askEntryPrice) {
                break;
            }

            while (!ask.isEmpty() && remainingQuantity > 0) {
                OrderEntry askOrderEntry = ask.peekFirst();
                long askOrderQuantity = askOrderEntry.getRemainingQuantity();
                tradeEvents.add(new TradeEvent(orderId, askOrderEntry.getOrderId(), stockCode, askEntryPrice, Math.min(remainingQuantity, askOrderQuantity), System.currentTimeMillis()));

                if (remainingQuantity <= askOrderQuantity) {
                    askOrderEntry.decreaseRemainingQuantity(remainingQuantity);
                    remainingQuantity = 0;

                    if (askOrderEntry.getRemainingQuantity() == 0) {
                        ask.pollFirst();
                        orderIndex.remove(askOrderEntry.getOrderId());
                    }

                    break;
                } else {
                    remainingQuantity -= askOrderQuantity;
                    ask.pollFirst();
                    orderIndex.remove(askOrderEntry.getOrderId());
                }
            }

            if (ask.isEmpty()) {
                asks.remove(askEntryPrice);
            }
        }

        if (remainingQuantity > 0) {
            OrderEntry orderEntry = new OrderEntry(orderCommand.orderId(), orderSide, orderType, orderPrice, remainingQuantity, System.currentTimeMillis());
            if (bids.containsKey(orderPrice)) {
                bids.get(orderPrice).add(orderEntry);
            } else {
                ArrayDeque<OrderEntry> bid = new ArrayDeque<>();
                bid.add(orderEntry);
                bids.put(orderPrice, bid);
            }

            orderIndex.put(orderId, orderEntry);
        }

        return tradeEvents;
    }

    private List<TradeEvent> limitSell(OrderCommand orderCommand) {
        long orderPrice = orderCommand.price();
        long orderId = orderCommand.orderId();
        OrderType orderType = orderCommand.orderType();
        OrderSide orderSide = orderCommand.orderSide();
        long remainingQuantity = orderCommand.quantity();
        String stockCode = orderCommand.stockCode();

        List<TradeEvent> tradeEvents = new ArrayList<>();

        while (!bids.isEmpty() && remainingQuantity > 0) {

            Map.Entry<Long, ArrayDeque<OrderEntry>> bidMapEntry = bids.firstEntry();
            ArrayDeque<OrderEntry> bid = bidMapEntry.getValue();
            long bidEntryPrice = bidMapEntry.getKey();

            if (orderPrice > bidEntryPrice) {
                break;
            }

            while (!bid.isEmpty() && remainingQuantity > 0) {
                OrderEntry bidOrderEntry = bid.peekFirst();
                long bidOrderQuantity = bidOrderEntry.getRemainingQuantity();
                tradeEvents.add(new TradeEvent(bidOrderEntry.getOrderId(), orderId, stockCode, bidEntryPrice, Math.min(remainingQuantity, bidOrderQuantity), System.currentTimeMillis()));

                if (remainingQuantity <= bidOrderQuantity) {
                    bidOrderEntry.decreaseRemainingQuantity(remainingQuantity);
                    remainingQuantity = 0;

                    if (bidOrderEntry.getRemainingQuantity() == 0) {
                        bid.pollFirst();
                        orderIndex.remove(bidOrderEntry.getOrderId());
                    }

                    break;
                } else {
                    remainingQuantity -= bidOrderQuantity;
                    bid.pollFirst();
                    orderIndex.remove(bidOrderEntry.getOrderId());
                }
            }

            if (bid.isEmpty()) {
                bids.remove(bidEntryPrice);
            }
        }

        if (remainingQuantity > 0) {
            OrderEntry orderEntry = new OrderEntry(orderCommand.orderId(), orderSide, orderType, orderPrice, remainingQuantity, System.currentTimeMillis());
            if (asks.containsKey(orderPrice)) {
                asks.get(orderPrice).add(orderEntry);
            } else {
                ArrayDeque<OrderEntry> bid = new ArrayDeque<>();
                bid.add(orderEntry);
                asks.put(orderPrice, bid);
            }

            orderIndex.put(orderId, orderEntry);
        }

        return tradeEvents;
    }
}