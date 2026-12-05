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

class OrderBookMarketBuyTest {

    private OrderBook orderBook;

    @BeforeEach
    void setUp() {
        orderBook = new OrderBook();
    }

    @Test
    @DisplayName("매도 호가가 없으면 체결되지 않고 매수 호가에도 남지 않는다")
    void noAsks_noTradeAndNotRested() {
        List<TradeEvent> trades = orderBook.order(marketBuy(1L, 10L));

        assertThat(trades).isEmpty();
        assertThat(orderBook.order(marketSell(2L, 10L))).isEmpty();
    }

    @Test
    @DisplayName("같은 수량의 매도 호가가 있으면 전량 체결된다")
    void sameQuantity_fullyFilled() {
        orderBook.order(limitSell(100L, 10_000L, 10L));

        List<TradeEvent> trades = orderBook.order(marketBuy(1L, 10L));

        assertThat(trades).hasSize(1);
        TradeEvent trade = trades.get(0);
        assertThat(trade.buyOrderId()).isEqualTo(1L);
        assertThat(trade.sellOrderId()).isEqualTo(100L);
        assertThat(trade.stockCode()).isEqualTo(STOCK_CODE);
        assertThat(trade.price()).isEqualTo(10_000L);
        assertThat(trade.quantity()).isEqualTo(10L);

        assertThat(orderBook.order(marketBuy(2L, 1L))).isEmpty();
    }

    @Test
    @DisplayName("가격을 지정하지 않으므로 매도 호가가 아무리 높아도 체결된다")
    void anyAskPrice_matches() {
        orderBook.order(limitSell(100L, 999_000L, 10L));

        List<TradeEvent> trades = orderBook.order(marketBuy(1L, 10L));

        assertThat(trades)
                .extracting(TradeEvent::sellOrderId, TradeEvent::price, TradeEvent::quantity)
                .containsExactly(tuple(100L, 999_000L, 10L));
    }

    @Test
    @DisplayName("매수 수량이 매도 수량보다 적으면 매도 주문이 부분 체결되어 잔량이 남는다")
    void buyLessThanAsk_askPartiallyFilled() {
        orderBook.order(limitSell(100L, 10_000L, 10L));

        List<TradeEvent> trades = orderBook.order(marketBuy(1L, 4L));

        assertThat(trades).extracting(TradeEvent::quantity).containsExactly(4L);
        assertThat(orderBook.order(marketBuy(2L, 10L)))
                .extracting(TradeEvent::sellOrderId, TradeEvent::quantity)
                .containsExactly(tuple(100L, 6L));
    }

    @Test
    @Timeout(1)
    @DisplayName("매도 호가를 모두 소진하고 남은 수량은 매수 호가에 등록되지 않고 사라진다")
    void buyMoreThanAsks_remainderDiscarded() {
        orderBook.order(limitSell(100L, 10_000L, 4L));

        List<TradeEvent> trades = orderBook.order(marketBuy(1L, 10L));

        assertThat(trades)
                .extracting(TradeEvent::sellOrderId, TradeEvent::quantity)
                .containsExactly(tuple(100L, 4L));
        assertThat(orderBook.order(marketSell(2L, 10L))).isEmpty();
    }

    @Test
    @Timeout(1)
    @DisplayName("가격 우선: 낮은 가격의 매도 호가부터 여러 가격대를 차례로 체결한다")
    void pricePriority_sweepsAcrossLevels() {
        orderBook.order(limitSell(102L, 10_200L, 5L));
        orderBook.order(limitSell(100L, 10_000L, 5L));
        orderBook.order(limitSell(101L, 10_100L, 5L));

        List<TradeEvent> trades = orderBook.order(marketBuy(1L, 12L));

        assertThat(trades)
                .extracting(TradeEvent::sellOrderId, TradeEvent::price, TradeEvent::quantity)
                .containsExactly(
                        tuple(100L, 10_000L, 5L),
                        tuple(101L, 10_100L, 5L),
                        tuple(102L, 10_200L, 2L)
                );
        assertThat(orderBook.order(marketBuy(2L, 10L)))
                .extracting(TradeEvent::sellOrderId, TradeEvent::price, TradeEvent::quantity)
                .containsExactly(tuple(102L, 10_200L, 3L));
    }

    @Test
    @DisplayName("시간 우선: 같은 가격이면 먼저 들어온 매도 주문부터 체결된다")
    void timePriority_firstInFirstOut() {
        orderBook.order(limitSell(100L, 10_000L, 5L));
        orderBook.order(limitSell(200L, 10_000L, 5L));

        List<TradeEvent> trades = orderBook.order(marketBuy(1L, 7L));

        assertThat(trades)
                .extracting(TradeEvent::sellOrderId, TradeEvent::quantity)
                .containsExactly(
                        tuple(100L, 5L),
                        tuple(200L, 2L)
                );
    }

    @Test
    @DisplayName("매수 호가는 시장가 매수와 체결되지 않고 그대로 남는다")
    void existingBids_untouched() {
        orderBook.order(limitBuy(100L, 10_000L, 5L));

        List<TradeEvent> trades = orderBook.order(marketBuy(1L, 5L));

        assertThat(trades).isEmpty();
        assertThat(orderBook.order(marketSell(2L, 10L)))
                .extracting(TradeEvent::buyOrderId, TradeEvent::quantity)
                .containsExactly(tuple(100L, 5L));
    }
}
