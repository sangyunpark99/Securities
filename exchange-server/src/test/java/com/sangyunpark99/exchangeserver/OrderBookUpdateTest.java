package com.sangyunpark99.exchangeserver;

import com.sangyunpark99.common.OrderBookUpdate;
import com.sangyunpark99.common.OrderSide;
import com.sangyunpark99.common.PriceLevel;
import com.sangyunpark99.exchangeserver.order.OrderBook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static com.sangyunpark99.exchangeserver.OrderFixture.*;
import static org.assertj.core.api.Assertions.assertThat;

class OrderBookUpdateTest {

    private OrderBook orderBook;

    @BeforeEach
    void setUp() {
        orderBook = new OrderBook();
    }

    @Test
    @DisplayName("지정가 주문이 호가창에 남으면 그 가격의 잔량이 증분으로 나온다")
    void restingOrder_levelAdded() {
        orderBook.order(limitBuy(1L, 10_000L, 10L));

        assertThat(drain().changes()).containsExactly(new PriceLevel(OrderSide.BUY, 10_000L, 10L));
    }

    @Test
    @DisplayName("같은 가격에 주문이 쌓이면 증분의 잔량은 그 가격의 합계다")
    void samePrice_quantitySummed() {
        orderBook.order(limitSell(1L, 10_000L, 10L));
        drain();

        orderBook.order(limitSell(2L, 10_000L, 5L));

        assertThat(drain().changes()).containsExactly(new PriceLevel(OrderSide.SELL, 10_000L, 15L));
    }

    @Test
    @DisplayName("일부 체결되면 반대편 가격의 줄어든 잔량이 증분으로 나온다")
    void partialFill_levelDecreased() {
        orderBook.order(limitSell(1L, 10_000L, 10L));
        drain();

        orderBook.order(limitBuy(2L, 10_000L, 4L));

        assertThat(drain().changes()).containsExactly(new PriceLevel(OrderSide.SELL, 10_000L, 6L));
    }

    @Test
    @DisplayName("여러 가격을 체결하고 남으면 사라진 가격은 0, 남은 가격과 새로 쌓인 가격이 한 증분에 담긴다")
    void sweepAndRest_changesInOneUpdate() {
        orderBook.order(limitSell(1L, 10_000L, 5L));
        orderBook.order(limitSell(2L, 10_100L, 5L));
        drain();

        orderBook.order(limitBuy(3L, 10_100L, 12L));

        assertThat(drain().changes()).containsExactly(
                new PriceLevel(OrderSide.SELL, 10_000L, 0L),
                new PriceLevel(OrderSide.SELL, 10_100L, 0L),
                new PriceLevel(OrderSide.BUY, 10_100L, 2L));
    }

    @Test
    @DisplayName("취소하면 그 가격의 잔량이 취소된 만큼 줄어든다")
    void cancel_levelDecreased() {
        orderBook.order(limitBuy(1L, 10_000L, 10L));
        orderBook.order(limitBuy(2L, 10_000L, 3L));
        drain();

        orderBook.cancel(1L);

        assertThat(drain().changes()).containsExactly(new PriceLevel(OrderSide.BUY, 10_000L, 3L));
    }

    @Test
    @DisplayName("호가가 바뀌지 않으면 증분이 없다")
    void noChange_empty() {
        orderBook.order(marketBuy(1L, 10L));

        assertThat(orderBook.drainUpdate(STOCK_CODE)).isEmpty();
    }

    @Test
    @DisplayName("증분을 꺼낼 때마다 seq가 1씩 늘어난다")
    void seq_increments() {
        orderBook.order(limitBuy(1L, 10_000L, 10L));
        long first = drain().seq();

        orderBook.order(limitBuy(2L, 10_100L, 10L));

        assertThat(drain().seq()).isEqualTo(first + 1);
    }

    private OrderBookUpdate drain() {
        return orderBook.drainUpdate(STOCK_CODE).orElseThrow();
    }
}
