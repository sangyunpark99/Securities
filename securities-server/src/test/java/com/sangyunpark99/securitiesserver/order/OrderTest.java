package com.sangyunpark99.securitiesserver.order;

import com.sangyunpark99.common.OrderSide;
import com.sangyunpark99.common.OrderType;
import com.sangyunpark99.securitiesserver.account.Account;
import com.sangyunpark99.securitiesserver.exception.BusinessException;
import com.sangyunpark99.securitiesserver.exception.ErrorCode;
import com.sangyunpark99.securitiesserver.user.User;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OrderTest {

    private static final String STOCK_CODE = "005930";

    private final Account account = Account.open(User.create("user@example.com", "홍길동", "password"), "110-1234-5678");

    @Test
    @DisplayName("지정가 주문을 만들면 값이 설정되고 접수 대기 상태로 시작한다")
    void limit_created() {
        Order order = Order.limit(account, STOCK_CODE, OrderSide.BUY, 70_000L, 10L);

        assertThat(order.getAccount()).isSameAs(account);
        assertThat(order.getStockCode()).isEqualTo(STOCK_CODE);
        assertThat(order.getSide()).isEqualTo(OrderSide.BUY);
        assertThat(order.getType()).isEqualTo(OrderType.LIMIT);
        assertThat(order.getPrice()).isEqualTo(70_000L);
        assertThat(order.getQuantity()).isEqualTo(10L);
        assertThat(order.getRemainingQuantity()).isEqualTo(10L);
        assertThat(order.getFilledQuantity()).isZero();
        assertThat(order.getStatus()).isEqualTo(OrderStatus.PENDING_NEW);
        assertThat(order.getCreatedAt()).isNotNull();
    }

    @Test
    @DisplayName("시장가 주문을 만들면 가격은 0이고 접수 대기 상태로 시작한다")
    void market_created() {
        Order order = Order.market(account, STOCK_CODE, OrderSide.SELL, 10L);

        assertThat(order.getType()).isEqualTo(OrderType.MARKET);
        assertThat(order.getSide()).isEqualTo(OrderSide.SELL);
        assertThat(order.getPrice()).isZero();
        assertThat(order.getRemainingQuantity()).isEqualTo(10L);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.PENDING_NEW);
    }

    @Test
    @DisplayName("create에 LIMIT을 주면 지정가 주문이, MARKET을 주면 시장가 주문이 만들어진다")
    void create_byType() {
        Order limit = Order.create(account, STOCK_CODE, OrderSide.BUY, OrderType.LIMIT, 70_000L, 10L);
        Order market = Order.create(account, STOCK_CODE, OrderSide.BUY, OrderType.MARKET, 0L, 10L);

        assertThat(limit.getType()).isEqualTo(OrderType.LIMIT);
        assertThat(limit.getPrice()).isEqualTo(70_000L);
        assertThat(market.getType()).isEqualTo(OrderType.MARKET);
        assertThat(market.getPrice()).isZero();
    }

    @Test
    @DisplayName("계좌가 없으면 ORDER_ACCOUNT_REQUIRED 예외가 발생한다")
    void nullAccount_throws() {
        assertErrorCode(() -> Order.limit(null, STOCK_CODE, OrderSide.BUY, 70_000L, 10L), ErrorCode.ORDER_ACCOUNT_REQUIRED);
        assertErrorCode(() -> Order.market(null, STOCK_CODE, OrderSide.BUY, 10L), ErrorCode.ORDER_ACCOUNT_REQUIRED);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t"})
    @DisplayName("종목 코드가 비어 있으면 INVALID_STOCK_CODE 예외가 발생한다")
    void blankStockCode_throws(String stockCode) {
        assertErrorCode(() -> Order.limit(account, stockCode, OrderSide.BUY, 70_000L, 10L), ErrorCode.INVALID_STOCK_CODE);
        assertErrorCode(() -> Order.market(account, stockCode, OrderSide.BUY, 10L), ErrorCode.INVALID_STOCK_CODE);
    }

    @Test
    @DisplayName("매수/매도 구분이 없으면 ORDER_SIDE_REQUIRED 예외가 발생한다")
    void nullSide_throws() {
        assertErrorCode(() -> Order.limit(account, STOCK_CODE, null, 70_000L, 10L), ErrorCode.ORDER_SIDE_REQUIRED);
        assertErrorCode(() -> Order.market(account, STOCK_CODE, null, 10L), ErrorCode.ORDER_SIDE_REQUIRED);
    }

    @ParameterizedTest
    @ValueSource(longs = {0L, -1L})
    @DisplayName("주문 수량이 0 이하이면 INVALID_ORDER_QUANTITY 예외가 발생한다")
    void nonPositiveQuantity_throws(long quantity) {
        assertErrorCode(() -> Order.limit(account, STOCK_CODE, OrderSide.BUY, 70_000L, quantity), ErrorCode.INVALID_ORDER_QUANTITY);
        assertErrorCode(() -> Order.market(account, STOCK_CODE, OrderSide.BUY, quantity), ErrorCode.INVALID_ORDER_QUANTITY);
    }

    @ParameterizedTest
    @ValueSource(longs = {0L, -1L})
    @DisplayName("지정가 주문의 가격이 0 이하이면 INVALID_LIMIT_PRICE 예외가 발생한다")
    void nonPositiveLimitPrice_throws(long price) {
        assertErrorCode(() -> Order.limit(account, STOCK_CODE, OrderSide.BUY, price, 10L), ErrorCode.INVALID_LIMIT_PRICE);
    }

    @ParameterizedTest
    @ValueSource(longs = {1L, 70_000L, -1L})
    @DisplayName("시장가 주문에 가격을 지정하면 INVALID_MARKET_PRICE 예외가 발생한다")
    void marketWithPrice_throws(long price) {
        assertErrorCode(() -> Order.create(account, STOCK_CODE, OrderSide.BUY, OrderType.MARKET, price, 10L), ErrorCode.INVALID_MARKET_PRICE);
    }

    @Test
    @DisplayName("주문 유형이 없으면 ORDER_TYPE_REQUIRED 예외가 발생한다")
    void nullType_throws() {
        assertErrorCode(() -> Order.create(account, STOCK_CODE, OrderSide.BUY, null, 70_000L, 10L), ErrorCode.ORDER_TYPE_REQUIRED);
    }

    @Test
    @DisplayName("일부 체결되면 PARTIALLY_FILLED, 모두 체결되면 FILLED가 된다")
    void fill_updatesStatus() {
        Order order = Order.limit(account, STOCK_CODE, OrderSide.BUY, 70_000L, 10L);

        order.fill(4L);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.PARTIALLY_FILLED);
        assertThat(order.getRemainingQuantity()).isEqualTo(6L);
        assertThat(order.getFilledQuantity()).isEqualTo(4L);

        order.fill(6L);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.FILLED);
        assertThat(order.getRemainingQuantity()).isZero();
    }

    @ParameterizedTest
    @ValueSource(longs = {0L, -1L, 11L})
    @DisplayName("체결 수량이 0 이하이거나 남은 수량보다 많으면 INVALID_FILL_QUANTITY 예외가 발생한다")
    void invalidFill_throws(long quantity) {
        Order order = Order.limit(account, STOCK_CODE, OrderSide.BUY, 70_000L, 10L);

        assertErrorCode(() -> order.fill(quantity), ErrorCode.INVALID_FILL_QUANTITY);
        assertThat(order.getRemainingQuantity()).isEqualTo(10L);
    }

    @Test
    @DisplayName("체결 없이 접수되면 NEW가 되고, 이미 체결된 주문은 접수해도 상태가 바뀌지 않는다")
    void accept_onlyFromPendingNew() {
        Order pending = Order.limit(account, STOCK_CODE, OrderSide.BUY, 70_000L, 10L);
        pending.accept();
        assertThat(pending.getStatus()).isEqualTo(OrderStatus.NEW);

        Order filled = Order.limit(account, STOCK_CODE, OrderSide.BUY, 70_000L, 10L);
        filled.fill(10L);
        filled.accept();
        assertThat(filled.getStatus()).isEqualTo(OrderStatus.FILLED);
    }

    @Test
    @DisplayName("남은 수량이 있으면 EXPIRED가 되고, 모두 체결됐으면 FILLED로 남는다")
    void expireRemaining() {
        Order partial = Order.market(account, STOCK_CODE, OrderSide.SELL, 10L);
        partial.fill(4L);
        partial.expireRemaining();
        assertThat(partial.getStatus()).isEqualTo(OrderStatus.EXPIRED);

        Order filled = Order.market(account, STOCK_CODE, OrderSide.SELL, 10L);
        filled.fill(10L);
        filled.expireRemaining();
        assertThat(filled.getStatus()).isEqualTo(OrderStatus.FILLED);
    }

    @Test
    @DisplayName("거부되면 REJECTED가 된다")
    void reject() {
        Order order = Order.limit(account, STOCK_CODE, OrderSide.BUY, 70_000L, 10L);

        order.reject();

        assertThat(order.getStatus()).isEqualTo(OrderStatus.REJECTED);
    }

    @Test
    @DisplayName("묶을 금액은 주문 가격 × 수량이고, long 범위를 넘으면 ORDER_AMOUNT_OVERFLOW 예외가 발생한다")
    void reservedAmountFor() {
        Order order = Order.limit(account, STOCK_CODE, OrderSide.BUY, 70_000L, 10L);
        assertThat(order.reservedAmountFor(10L)).isEqualTo(700_000L);
        assertThat(order.reservedAmountFor(3L)).isEqualTo(210_000L);

        Order huge = Order.limit(account, STOCK_CODE, OrderSide.BUY, Long.MAX_VALUE, 2L);
        assertErrorCode(() -> huge.reservedAmountFor(2L), ErrorCode.ORDER_AMOUNT_OVERFLOW);
    }

    private static void assertErrorCode(ThrowingCallable callable, ErrorCode errorCode) {
        assertThatThrownBy(callable)
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(errorCode));
    }
}
