package com.sangyunpark99.exchangeserver;

import com.sangyunpark99.common.TradeEvent;
import com.sangyunpark99.exchangeserver.exception.ErrorCode;
import com.sangyunpark99.exchangeserver.exception.OrderException;
import com.sangyunpark99.exchangeserver.order.OrderBook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static com.sangyunpark99.exchangeserver.OrderFixture.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

class OrderBookCancelTest {

    private OrderBook orderBook;

    @BeforeEach
    void setUp() {
        orderBook = new OrderBook();
    }

    @Test
    @DisplayName("호가창에 남은 매수 주문을 취소하면 이후 매도 주문과 체결되지 않는다")
    void cancelRestingBid_notMatchedAfterward() {
        orderBook.order(limitBuy(1L, 10_000L, 10L));

        orderBook.cancel(1L);

        assertThat(orderBook.order(limitSell(2L, 10_000L, 10L))).isEmpty();
    }

    @Test
    @DisplayName("호가창에 남은 매도 주문을 취소하면 이후 매수 주문과 체결되지 않는다")
    void cancelRestingAsk_notMatchedAfterward() {
        orderBook.order(limitSell(1L, 10_000L, 10L));

        orderBook.cancel(1L);

        assertThat(orderBook.order(limitBuy(2L, 10_000L, 10L))).isEmpty();
    }

    @Test
    @DisplayName("일부 체결된 주문을 취소하면 남은 수량이 호가창에서 사라진다")
    void cancelPartiallyFilled_remainderRemoved() {
        orderBook.order(limitBuy(1L, 10_000L, 10L));
        orderBook.order(limitSell(2L, 10_000L, 4L));

        orderBook.cancel(1L);

        assertThat(orderBook.order(limitSell(3L, 10_000L, 6L))).isEmpty();
    }

    @Test
    @DisplayName("같은 가격대의 주문 하나를 취소해도 나머지 주문의 시간 우선 순서는 유지된다")
    void cancelOneInSamePrice_othersKeepOrder() {
        orderBook.order(limitBuy(1L, 10_000L, 5L));
        orderBook.order(limitBuy(2L, 10_000L, 5L));
        orderBook.order(limitBuy(3L, 10_000L, 5L));

        orderBook.cancel(2L);

        List<TradeEvent> trades = orderBook.order(limitSell(4L, 10_000L, 10L));
        assertThat(trades)
                .extracting(TradeEvent::buyOrderId, TradeEvent::quantity)
                .containsExactly(tuple(1L, 5L), tuple(3L, 5L));
    }

    @Test
    @DisplayName("가격대의 마지막 주문을 취소하면 그 가격대가 사라지고 다음 가격대부터 체결된다")
    void cancelLastInPriceLevel_levelRemoved() {
        orderBook.order(limitBuy(1L, 10_000L, 5L));
        orderBook.order(limitBuy(2L, 9_900L, 5L));

        orderBook.cancel(1L);

        List<TradeEvent> trades = orderBook.order(marketSell(3L, 10L));
        assertThat(trades)
                .extracting(TradeEvent::buyOrderId, TradeEvent::price, TradeEvent::quantity)
                .containsExactly(tuple(2L, 9_900L, 5L));
    }

    @Test
    @DisplayName("없는 주문 번호를 취소하면 ORDER_NOT_FOUND 예외가 발생한다")
    void unknownOrderId_notFound() {
        assertThatThrownBy(() -> orderBook.cancel(1L))
                .isInstanceOfSatisfying(OrderException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.ORDER_NOT_FOUND));
    }

    @Test
    @DisplayName("전량 체결된 주문을 취소하면 ORDER_NOT_FOUND 예외가 발생한다")
    void fullyFilled_notFound() {
        orderBook.order(limitBuy(1L, 10_000L, 10L));
        orderBook.order(limitSell(2L, 10_000L, 10L));

        assertThatThrownBy(() -> orderBook.cancel(1L))
                .isInstanceOfSatisfying(OrderException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.ORDER_NOT_FOUND));
    }

    @Test
    @DisplayName("호가창에 남지 않는 시장가 주문을 취소하면 ORDER_NOT_FOUND 예외가 발생한다")
    void marketOrder_notFound() {
        orderBook.order(marketBuy(1L, 10L));

        assertThatThrownBy(() -> orderBook.cancel(1L))
                .isInstanceOfSatisfying(OrderException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.ORDER_NOT_FOUND));
    }

    @Test
    @DisplayName("같은 주문을 두 번 취소하면 두 번째는 ORDER_NOT_FOUND 예외가 발생한다")
    void cancelTwice_secondNotFound() {
        orderBook.order(limitBuy(1L, 10_000L, 10L));
        orderBook.cancel(1L);

        assertThatThrownBy(() -> orderBook.cancel(1L))
                .isInstanceOfSatisfying(OrderException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.ORDER_NOT_FOUND));
    }
}
