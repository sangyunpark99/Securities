package com.sangyunpark99.exchangeserver;

import com.sangyunpark99.common.OrderSide;
import com.sangyunpark99.common.OrderType;
import com.sangyunpark99.common.TradeEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

class OrderBookLimitSellTest {

    private static final String STOCK_CODE = "005930";

    private OrderBook orderBook;

    @BeforeEach
    void setUp() {
        orderBook = new OrderBook();
    }

    @Test
    @DisplayName("매수 호가가 없으면 체결되지 않고 매도 호가에 등록된다")
    void noBids_restsOnAsk() {
        List<TradeEvent> trades = orderBook.order(limitSell(1L, 10_000L, 10L));

        assertThat(trades).isEmpty();

        List<TradeEvent> next = orderBook.order(limitBuy(2L, 10_000L, 10L));
        assertThat(next)
                .extracting(TradeEvent::buyOrderId, TradeEvent::sellOrderId, TradeEvent::quantity)
                .containsExactly(tuple(2L, 1L, 10L));
    }

    @Test
    @DisplayName("최고 매수가가 매도 지정가보다 낮으면 체결되지 않는다")
    void bidLowerThanSellPrice_noTrade() {
        orderBook.order(limitBuy(100L, 9_900L, 10L));

        List<TradeEvent> trades = orderBook.order(limitSell(1L, 10_000L, 10L));

        assertThat(trades).isEmpty();
    }

    @Test
    @DisplayName("같은 가격, 같은 수량이면 전량 체결되고 양쪽 주문이 호가창에서 사라진다")
    void samePriceSameQuantity_fullyFilled() {
        orderBook.order(limitBuy(100L, 10_000L, 10L));

        List<TradeEvent> trades = orderBook.order(limitSell(1L, 10_000L, 10L));

        assertThat(trades).hasSize(1);
        TradeEvent trade = trades.get(0);
        assertThat(trade.buyOrderId()).isEqualTo(100L);
        assertThat(trade.sellOrderId()).isEqualTo(1L);
        assertThat(trade.stockCode()).isEqualTo(STOCK_CODE);
        assertThat(trade.price()).isEqualTo(10_000L);
        assertThat(trade.quantity()).isEqualTo(10L);

        assertThat(orderBook.order(limitSell(2L, 10_000L, 1L))).isEmpty();
        assertThat(orderBook.order(limitBuy(3L, 10_000L, 10L)))
                .extracting(TradeEvent::sellOrderId, TradeEvent::quantity)
                .containsExactly(tuple(2L, 1L));
    }

    @Test
    @DisplayName("매도 수량이 매수 수량보다 적으면 매수 주문이 부분 체결되어 잔량이 남는다")
    void sellLessThanBid_bidPartiallyFilled() {
        orderBook.order(limitBuy(100L, 10_000L, 10L));

        List<TradeEvent> trades = orderBook.order(limitSell(1L, 10_000L, 4L));

        assertThat(trades).extracting(TradeEvent::quantity).containsExactly(4L);

        assertThat(orderBook.order(limitSell(2L, 10_000L, 10L)))
                .extracting(TradeEvent::buyOrderId, TradeEvent::quantity)
                .containsExactly(tuple(100L, 6L));
    }

    @Test
    @Timeout(1)
    @DisplayName("매도 수량이 매수 수량보다 많으면 매수 호가를 소진하고 남은 수량은 매도 호가에 등록된다")
    void sellMoreThanBid_remainderRestsOnAsk() {
        orderBook.order(limitBuy(100L, 10_000L, 4L));

        List<TradeEvent> trades = orderBook.order(limitSell(1L, 10_000L, 10L));

        assertThat(trades)
                .extracting(TradeEvent::buyOrderId, TradeEvent::quantity)
                .containsExactly(tuple(100L, 4L));

        assertThat(orderBook.order(limitBuy(2L, 10_000L, 10L)))
                .extracting(TradeEvent::sellOrderId, TradeEvent::quantity)
                .containsExactly(tuple(1L, 6L));
    }

    @Test
    @DisplayName("매도 지정가보다 높은 매수 호가가 있으면 매수 호가의 가격으로 체결된다")
    void higherBid_tradesAtBidPrice() {
        orderBook.order(limitBuy(100L, 10_100L, 10L));

        List<TradeEvent> trades = orderBook.order(limitSell(1L, 10_000L, 10L));

        assertThat(trades).extracting(TradeEvent::price).containsExactly(10_100L);
    }

    @Test
    @Timeout(1)
    @DisplayName("가격 우선: 높은 가격의 매수 호가부터 체결하고, 지정가보다 낮은 가격대는 체결하지 않는다")
    void pricePriority_sweepsFromHighestBid() {
        orderBook.order(limitBuy(99L, 9_900L, 5L));
        orderBook.order(limitBuy(100L, 10_000L, 5L));
        orderBook.order(limitBuy(101L, 10_100L, 5L));

        List<TradeEvent> trades = orderBook.order(limitSell(1L, 10_000L, 12L));

        assertThat(trades)
                .extracting(TradeEvent::buyOrderId, TradeEvent::price, TradeEvent::quantity)
                .containsExactly(
                        tuple(101L, 10_100L, 5L),
                        tuple(100L, 10_000L, 5L)
                );

        assertThat(orderBook.order(limitSell(2L, 9_900L, 5L)))
                .extracting(TradeEvent::buyOrderId, TradeEvent::price, TradeEvent::quantity)
                .containsExactly(tuple(99L, 9_900L, 5L));
        assertThat(orderBook.order(limitBuy(3L, 10_000L, 10L)))
                .extracting(TradeEvent::sellOrderId, TradeEvent::price, TradeEvent::quantity)
                .containsExactly(tuple(1L, 10_000L, 2L));
    }

    @Test
    @DisplayName("시간 우선: 같은 가격이면 먼저 들어온 매수 주문부터 체결된다")
    void timePriority_firstInFirstOut() {
        orderBook.order(limitBuy(100L, 10_000L, 5L));
        orderBook.order(limitBuy(200L, 10_000L, 5L));

        List<TradeEvent> trades = orderBook.order(limitSell(1L, 10_000L, 7L));

        assertThat(trades)
                .extracting(TradeEvent::buyOrderId, TradeEvent::quantity)
                .containsExactly(
                        tuple(100L, 5L),
                        tuple(200L, 2L)
                );

        assertThat(orderBook.order(limitSell(2L, 10_000L, 10L)))
                .extracting(TradeEvent::buyOrderId, TradeEvent::quantity)
                .containsExactly(tuple(200L, 3L));
    }

    @Test
    @DisplayName("같은 가격에 매도 주문이 여러 건 대기하면 들어온 순서대로 체결된다")
    void multipleAsksSamePrice_queuedInOrder() {
        orderBook.order(limitSell(1L, 10_000L, 3L));
        orderBook.order(limitSell(2L, 10_000L, 4L));

        List<TradeEvent> trades = orderBook.order(limitBuy(3L, 10_000L, 7L));

        assertThat(trades)
                .extracting(TradeEvent::sellOrderId, TradeEvent::quantity)
                .containsExactly(
                        tuple(1L, 3L),
                        tuple(2L, 4L)
                );
    }

    private OrderCommand limitSell(long orderId, long price, long quantity) {
        return new OrderCommand(orderId, STOCK_CODE, OrderSide.SELL, OrderType.LIMIT,
                price, quantity, quantity, System.currentTimeMillis());
    }

    private OrderCommand limitBuy(long orderId, long price, long quantity) {
        return new OrderCommand(orderId, STOCK_CODE, OrderSide.BUY, OrderType.LIMIT,
                price, quantity, quantity, System.currentTimeMillis());
    }
}
