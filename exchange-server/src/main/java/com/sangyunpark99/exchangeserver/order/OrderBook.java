package com.sangyunpark99.exchangeserver.order;

import com.sangyunpark99.common.OrderSide;
import com.sangyunpark99.common.OrderBookUpdate;
import com.sangyunpark99.common.OrderType;
import com.sangyunpark99.common.PriceLevel;
import com.sangyunpark99.common.TradeEvent;
import com.sangyunpark99.exchangeserver.exception.ErrorCode;
import com.sangyunpark99.exchangeserver.exception.OrderException;

import java.util.*;

public class OrderBook {

    private final TreeMap<Long, ArrayDeque<OrderEntry>> bids = new TreeMap<>(Comparator.reverseOrder()); // 매수 호가
    private final TreeMap<Long, ArrayDeque<OrderEntry>> asks = new TreeMap<>(); // 매도 호가
    private final HashMap<Long, OrderEntry> orderIndex = new HashMap<>();
    private final Map<Long, Long> bidQuantities = new HashMap<>();
    private final Map<Long, Long> askQuantities = new HashMap<>();
    private final Set<Level> touched = new LinkedHashSet<>();
    private long seq;

    public List<TradeEvent> order(OrderCommand orderCommand) {

        OrderType orderType = orderCommand.orderType();
        OrderSide orderSide = orderCommand.orderSide();

        TreeMap<Long, ArrayDeque<OrderEntry>> oppositeBook = (orderSide == OrderSide.BUY) ? asks: bids;
        TreeMap<Long, ArrayDeque<OrderEntry>> targetBook = (orderSide == OrderSide.BUY) ? bids: asks;

        MatchResult matchResult = matchOrder(oppositeBook, orderCommand);

        if(orderType == OrderType.LIMIT) {
            restOrder(targetBook, orderCommand, matchResult.remainingQuantity());
        }

        return matchResult.tradeEvents();
    }

    public void cancel(long orderId) {
        OrderEntry orderEntry = orderIndex.get(orderId);
        if(orderEntry == null) {
            throw new OrderException(ErrorCode.ORDER_NOT_FOUND);
        }

        long price = orderEntry.getPrice();
        OrderSide orderSide = orderEntry.getSide();

        TreeMap<Long, ArrayDeque<OrderEntry>> target = orderSide == OrderSide.BUY ? bids : asks;

        ArrayDeque<OrderEntry> targetEntries = target.get(price);
        changeQuantity(orderSide, price, -orderEntry.getRemainingQuantity());

        targetEntries.remove(orderEntry);
        orderIndex.remove(orderId);

        if(targetEntries.isEmpty()) {
            target.remove(price);
        }
    }


    private MatchResult matchOrder(TreeMap<Long, ArrayDeque<OrderEntry>> oppositeBooks, OrderCommand orderCommand) {
        long remainingQuantity = orderCommand.remainingQuantity();
        List<TradeEvent> tradeEvents = new ArrayList<>();

        while(!oppositeBooks.isEmpty() && remainingQuantity > 0) {
            Map.Entry<Long, ArrayDeque<OrderEntry>> oppositeBookMapEntry = oppositeBooks.firstEntry();
            ArrayDeque<OrderEntry> oppositeBook = oppositeBookMapEntry.getValue();
            long price = oppositeBookMapEntry.getKey();

            if(!isPriceMatch(orderCommand, price)) {
                break;
            }

            while(!oppositeBook.isEmpty() && remainingQuantity > 0) {
                OrderEntry oppositeBookOrderEntry = oppositeBook.peekFirst();
                long oppositeQuantity = oppositeBookOrderEntry.getRemainingQuantity();
                long matchedQuantity = Math.min(remainingQuantity, oppositeQuantity);

                oppositeBookOrderEntry.decreaseRemainingQuantity(matchedQuantity);
                changeQuantity(oppositeBookOrderEntry.getSide(), price, -matchedQuantity);
                remainingQuantity -= matchedQuantity;

                tradeEvents.add(createTradeEvent(orderCommand, oppositeBookOrderEntry, price, matchedQuantity));

                if(oppositeBookOrderEntry.getRemainingQuantity() == 0) {
                    oppositeBook.pollFirst();
                    orderIndex.remove(oppositeBookOrderEntry.getOrderId());
                }
            }

            if(oppositeBook.isEmpty()) {
                oppositeBooks.remove(price);
            }
        }

        return new MatchResult(tradeEvents, remainingQuantity);
    }

    private void restOrder(Map<Long, ArrayDeque<OrderEntry>> targetBook, OrderCommand orderCommand, long remainingQuantity) {
        if(remainingQuantity <= 0) return;

        OrderSide orderSide = orderCommand.orderSide();
        long orderPrice = orderCommand.price();
        OrderType orderType = orderCommand.orderType();
        long orderId = orderCommand.orderId();

        OrderEntry orderEntry = new OrderEntry(orderId, orderSide, orderType, orderPrice, remainingQuantity, System.currentTimeMillis());

        targetBook.computeIfAbsent(orderPrice, k -> new ArrayDeque<>()).add(orderEntry);
        orderIndex.put(orderId, orderEntry);
        changeQuantity(orderSide, orderPrice, remainingQuantity);
    }

    public Optional<OrderBookUpdate> drainUpdate(String stockCode) {
        if (touched.isEmpty()) {
            return Optional.empty();
        }

        List<PriceLevel> changes = touched.stream()
                .map(level -> new PriceLevel(level.side(), level.price(),
                        quantitiesOf(level.side()).getOrDefault(level.price(), 0L)))
                .toList();
        touched.clear();
        return Optional.of(new OrderBookUpdate(stockCode, ++seq, changes));
    }

    private void changeQuantity(OrderSide side, long price, long delta) {
        quantitiesOf(side).merge(price, delta, (current, change) -> current + change == 0 ? null : current + change);
        touched.add(new Level(side, price));
    }

    private Map<Long, Long> quantitiesOf(OrderSide side) {
        return side == OrderSide.BUY ? bidQuantities : askQuantities;
    }

    private record Level(OrderSide side, long price) {}

    private record MatchResult(List<TradeEvent> tradeEvents, long remainingQuantity){}

    private boolean isPriceMatch(OrderCommand orderCommand, long oppositePrice) {
        OrderSide orderSide = orderCommand.orderSide();

        if(orderCommand.orderType() == OrderType.MARKET) {
            return true;
        }

        if(orderSide == OrderSide.BUY) {
            return orderCommand.price() >= oppositePrice;
        }

        if(orderSide == OrderSide.SELL) {
            return orderCommand.price() <= oppositePrice;
        }

        return false;
    }

    private TradeEvent createTradeEvent(OrderCommand takeOrder, OrderEntry makerOrder, long price, long quantity) {
        if(takeOrder.orderSide() == OrderSide.BUY) {
            return new TradeEvent(takeOrder.orderId(), makerOrder.getOrderId(), takeOrder.stockCode(), price, quantity, System.currentTimeMillis());
        }

        if(takeOrder.orderSide() == OrderSide.SELL) {
            return new TradeEvent(makerOrder.getOrderId(),takeOrder.orderId(), takeOrder.stockCode(), price, quantity, System.currentTimeMillis());
        }

        throw new IllegalArgumentException();
    }
}