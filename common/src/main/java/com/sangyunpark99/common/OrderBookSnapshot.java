package com.sangyunpark99.common;

import java.util.List;

public record OrderBookSnapshot(
        String stockCode,
        long seq,
        List<PriceLevel> bids,
        List<PriceLevel> asks
) {
}
