package com.sangyunpark99.common;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

public class OrderBookMirror {

    private final String stockCode;
    private final TreeMap<Long, Long> bids = new TreeMap<>(Comparator.reverseOrder());
    private final TreeMap<Long, Long> asks = new TreeMap<>();
    private long seq;

    public OrderBookMirror(String stockCode) {
        this.stockCode = stockCode;
    }

    public static OrderBookMirror from(OrderBookSnapshot snapshot) {
        OrderBookMirror mirror = new OrderBookMirror(snapshot.stockCode());
        snapshot.bids().forEach(level -> mirror.bids.put(level.price(), level.quantity()));
        snapshot.asks().forEach(level -> mirror.asks.put(level.price(), level.quantity()));
        mirror.seq = snapshot.seq();
        return mirror;
    }

    public void apply(OrderBookUpdate update) {
        for (PriceLevel level : update.changes()) {
            TreeMap<Long, Long> levels = level.side() == OrderSide.BUY ? bids : asks;
            if (level.quantity() == 0) {
                levels.remove(level.price());
            } else {
                levels.put(level.price(), level.quantity());
            }
        }
        seq = update.seq();
    }

    public OrderBookSnapshot snapshot() {
        return new OrderBookSnapshot(stockCode, seq, levels(OrderSide.BUY, bids), levels(OrderSide.SELL, asks));
    }

    private static List<PriceLevel> levels(OrderSide side, Map<Long, Long> levels) {
        return levels.entrySet().stream()
                .map(entry -> new PriceLevel(side, entry.getKey(), entry.getValue()))
                .toList();
    }
}
