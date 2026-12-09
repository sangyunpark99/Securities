package com.sangyunpark99.common;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class OrderBookMirrorTest {

    @Test
    @DisplayName("증분을 적용하면 매수는 높은 가격부터, 매도는 낮은 가격부터 스냅샷에 담긴다")
    void apply_sortedSnapshot() {
        OrderBookMirror mirror = new OrderBookMirror("005930");

        mirror.apply(new OrderBookUpdate("005930", 1L, List.of(
                new PriceLevel(OrderSide.BUY, 9_900L, 5L),
                new PriceLevel(OrderSide.BUY, 10_000L, 10L),
                new PriceLevel(OrderSide.SELL, 10_200L, 7L),
                new PriceLevel(OrderSide.SELL, 10_100L, 3L))));

        OrderBookSnapshot snapshot = mirror.snapshot();
        assertEquals(1L, snapshot.seq());
        assertEquals(List.of(new PriceLevel(OrderSide.BUY, 10_000L, 10L), new PriceLevel(OrderSide.BUY, 9_900L, 5L)),
                snapshot.bids());
        assertEquals(List.of(new PriceLevel(OrderSide.SELL, 10_100L, 3L), new PriceLevel(OrderSide.SELL, 10_200L, 7L)),
                snapshot.asks());
    }

    @Test
    @DisplayName("잔량 0인 증분은 그 가격을 지우고, 마지막 seq가 스냅샷에 남는다")
    void zeroQuantity_removed() {
        OrderBookMirror mirror = new OrderBookMirror("005930");
        mirror.apply(new OrderBookUpdate("005930", 1L, List.of(new PriceLevel(OrderSide.BUY, 10_000L, 10L))));

        mirror.apply(new OrderBookUpdate("005930", 2L, List.of(new PriceLevel(OrderSide.BUY, 10_000L, 0L))));

        OrderBookSnapshot snapshot = mirror.snapshot();
        assertEquals(2L, snapshot.seq());
        assertEquals(List.of(), snapshot.bids());
    }

    @Test
    @DisplayName("스냅샷으로 만든 복사본은 같은 호가와 seq를 갖고, 이어지는 증분을 적용할 수 있다")
    void fromSnapshot_thenApply() {
        OrderBookSnapshot snapshot = new OrderBookSnapshot("005930", 5L,
                List.of(new PriceLevel(OrderSide.BUY, 10_000L, 10L)),
                List.of(new PriceLevel(OrderSide.SELL, 10_100L, 3L)));

        OrderBookMirror mirror = OrderBookMirror.from(snapshot);
        assertEquals(snapshot, mirror.snapshot());

        mirror.apply(new OrderBookUpdate("005930", 6L, List.of(new PriceLevel(OrderSide.SELL, 10_100L, 0L))));

        assertEquals(6L, mirror.snapshot().seq());
        assertEquals(List.of(), mirror.snapshot().asks());
    }
}
