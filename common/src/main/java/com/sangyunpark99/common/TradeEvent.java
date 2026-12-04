package com.sangyunpark99.common;

public record TradeEvent(
        long buyOrderId,
        long sellOrderId,
        String stockCode,
        long price,
        long quantity,
        long timestamp
) {
}