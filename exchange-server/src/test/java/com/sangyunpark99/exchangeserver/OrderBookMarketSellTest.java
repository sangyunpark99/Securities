package com.sangyunpark99.exchangeserver;

import com.sangyunpark99.common.TradeEvent;
import com.sangyunpark99.exchangeserver.order.OrderBook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.util.List;

import static com.sangyunpark99.exchangeserver.OrderFixture.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

class OrderBookMarketSellTest {

    private OrderBook orderBook;

    @BeforeEach
    void setUp() {
        orderBook = new OrderBook();
    }

    @Test
    @DisplayName("매수 호가가 없으면 체결되지 않고 매도 호가에도 남지 않는다")
    void noBids_noTradeAndNotRested() {
        List<TradeEvent> trades = orderBook.order(marketSell(1L, 10L));

        assertThat(trades).isEmpty();
        assertThat(orderBook.order(limitBuy(2L, 999_000L, 10L))).isEmpty();
    }

    @Test
    @DisplayName("같은 수량의 매수 호가가 있으면 전량 체결된다")
    void sameQuantity_fullyFilled() {
        orderBook.order(limitBuy(100L, 10_000L, 10L));

        List<TradeEvent> trades = orderBook.order(marketSell(1L, 10L));

        assertThat(trades).hasSize(1);
        TradeEvent trade = trades.get(0);
        assertThat(trade.buyOrderId()).isEqualTo(100L);
        assertThat(trade.sellOrderId()).isEqualTo(1L);
        assertThat(trade.stockCode()).isEqualTo(STOCK_CODE);
        assertThat(trade.price()).isEqualTo(10_000L);
        assertThat(trade.quantity()).isEqualTo(10L);

        assertThat(orderBook.order(marketSell(2L, 1L))).isEmpty();
    }

    @Test
    @DisplayName("가격을 지정하지 않으므로 매수 호가가 아무리 낮아도 체결된다")
    void anyBidPrice_matches() {
        orderBook.order(limitBuy(100L, 1L, 10L));

        List<TradeEvent> trades = orderBook.order(marketSell(1L, 10L));

        assertThat(trades)
                .extracting(TradeEvent::buyOrderId, TradeEvent::price, TradeEvent::quantity)
                .containsExactly(tuple(100L, 1L, 10L));
    }

    @Test
    @DisplayName("매도 수량이 매수 수량보다 적으면 매수 주문이 부분 체결되어 잔량이 남는다")
    void sellLessThanBid_bidPartiallyFilled() {
        orderBook.order(limitBuy(100L, 10_000L, 10L));

        List<TradeEvent> trades = orderBook.order(marketSell(1L, 4L));

        assertThat(trades).extracting(TradeEvent::quantity).containsExactly(4L);
        assertThat(orderBook.order(marketSell(2L, 10L)))
                .extracting(TradeEvent::buyOrderId, TradeEvent::quantity)
                .containsExactly(tuple(100L, 6L));
    }

    @Test
    @Timeout(1)
    @DisplayName("매수 호가를 모두 소진하고 남은 수량은 매도 호가에 등록되지 않고 사라진다")
    void sellMoreThanBids_remainderDiscarded() {
        orderBook.order(limitBuy(100L, 10_000L, 4L));

        List<TradeEvent> trades = orderBook.order(marketSell(1L, 10L));

        assertThat(trades)
                .extracting(TradeEvent::buyOrderId, TradeEvent::quantity)
                .containsExactly(tuple(100L, 4L));
        assertThat(orderBook.order(limitBuy(2L, 999_000L, 10L))).isEmpty();
    }

    @Test
    @Timeout(1)
    @DisplayName("가격 우선: 높은 가격의 매수 호가부터 여러 가격대를 차례로 체결한다")
    void pricePriority_sweepsAcrossLevels() {
        orderBook.order(limitBuy(98L, 9_800L, 5L));
        orderBook.order(limitBuy(100L, 10_000L, 5L));
        orderBook.order(limitBuy(99L, 9_900L, 5L));

        List<TradeEvent> trades = orderBook.order(marketSell(1L, 12L));

        assertThat(trades)
                .extracting(TradeEvent::buyOrderId, TradeEvent::price, TradeEvent::quantity)
                .containsExactly(
                        tuple(100L, 10_000L, 5L),
                        tuple(99L, 9_900L, 5L),
                        tuple(98L, 9_800L, 2L)
                );
        assertThat(orderBook.order(marketSell(2L, 10L)))
                .extracting(TradeEvent::buyOrderId, TradeEvent::price, TradeEvent::quantity)
                .containsExactly(tuple(98L, 9_800L, 3L));
    }

    @Test
    @DisplayName("시간 우선: 같은 가격이면 먼저 들어온 매수 주문부터 체결된다")
    void timePriority_firstInFirstOut() {
        orderBook.order(limitBuy(100L, 10_000L, 5L));
        orderBook.order(limitBuy(200L, 10_000L, 5L));

        List<TradeEvent> trades = orderBook.order(marketSell(1L, 7L));

        assertThat(trades)
                .extracting(TradeEvent::buyOrderId, TradeEvent::quantity)
                .containsExactly(
                        tuple(100L, 5L),
                        tuple(200L, 2L)
                );
    }

    @Test
    @DisplayName("매도 호가는 시장가 매도와 체결되지 않고 그대로 남는다")
    void existingAsks_untouched() {
        orderBook.order(limitSell(100L, 10_000L, 5L));

        List<TradeEvent> trades = orderBook.order(marketSell(1L, 5L));

        assertThat(trades).isEmpty();
        assertThat(orderBook.order(limitBuy(2L, 10_000L, 10L)))
                .extracting(TradeEvent::sellOrderId, TradeEvent::quantity)
                .containsExactly(tuple(100L, 5L));
    }
}
