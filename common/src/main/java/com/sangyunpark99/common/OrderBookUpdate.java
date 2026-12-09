package com.sangyunpark99.common;

import java.util.List;

public record OrderBookUpdate(
        String stockCode,
        long seq,
        List<PriceLevel> changes
) {
}
