package com.sangyunpark99.securitiesserver.holding;

import com.sangyunpark99.securitiesserver.account.Account;
import com.sangyunpark99.securitiesserver.exception.BusinessException;
import com.sangyunpark99.securitiesserver.exception.ErrorCode;
import com.sangyunpark99.securitiesserver.user.User;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class HoldingTest {

    private static final String STOCK_CODE = "005930";

    private final Account account = Account.open(User.create("user@example.com", "홍길동", "password"), "110-1234-5678");

    @Test
    @DisplayName("보유 주식을 만들면 보유 수량과 묶인 수량이 0으로 시작한다")
    void open() {
        Holding holding = Holding.open(account, STOCK_CODE);

        assertThat(holding.getAccount()).isSameAs(account);
        assertThat(holding.getStockCode()).isEqualTo(STOCK_CODE);
        assertThat(holding.getQuantity()).isZero();
        assertThat(holding.getReservedQuantity()).isZero();
        assertThat(holding.getAvailableQuantity()).isZero();
    }

    @Test
    @DisplayName("계좌가 없으면 HOLDING_ACCOUNT_REQUIRED 예외가 발생한다")
    void nullAccount_throws() {
        assertErrorCode(() -> Holding.open(null, STOCK_CODE), ErrorCode.HOLDING_ACCOUNT_REQUIRED);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" "})
    @DisplayName("종목 코드가 비어 있으면 INVALID_STOCK_CODE 예외가 발생한다")
    void blankStockCode_throws(String stockCode) {
        assertErrorCode(() -> Holding.open(account, stockCode), ErrorCode.INVALID_STOCK_CODE);
    }

    @Test
    @DisplayName("주식을 더하면 보유 수량이 늘어난다")
    void add() {
        Holding holding = Holding.open(account, STOCK_CODE);

        holding.add(10L);
        holding.add(5L);

        assertThat(holding.getQuantity()).isEqualTo(15L);
        assertThat(holding.getAvailableQuantity()).isEqualTo(15L);
    }

    @Test
    @DisplayName("보유 수량이 long 범위를 넘으면 HOLDING_LIMIT_EXCEEDED 예외가 발생한다")
    void addOverflow_throws() {
        Holding holding = Holding.open(account, STOCK_CODE);
        holding.add(Long.MAX_VALUE);

        assertErrorCode(() -> holding.add(1L), ErrorCode.HOLDING_LIMIT_EXCEEDED);
    }

    @Test
    @DisplayName("주식을 묶으면 매도 가능 수량이 그만큼 줄어든다")
    void reserve() {
        Holding holding = holdingOf(10L);

        holding.reserve(4L);

        assertThat(holding.getQuantity()).isEqualTo(10L);
        assertThat(holding.getReservedQuantity()).isEqualTo(4L);
        assertThat(holding.getAvailableQuantity()).isEqualTo(6L);
    }

    @Test
    @DisplayName("매도 가능 수량보다 많이 묶으면 INSUFFICIENT_HOLDINGS 예외가 발생하고 묶인 수량은 그대로다")
    void reserveMoreThanAvailable_throws() {
        Holding holding = holdingOf(10L);
        holding.reserve(7L);

        assertErrorCode(() -> holding.reserve(4L), ErrorCode.INSUFFICIENT_HOLDINGS);
        assertThat(holding.getReservedQuantity()).isEqualTo(7L);
    }

    @Test
    @DisplayName("묶인 주식을 풀면 매도 가능 수량이 다시 늘어난다")
    void release() {
        Holding holding = holdingOf(10L);
        holding.reserve(4L);

        holding.release(3L);

        assertThat(holding.getReservedQuantity()).isEqualTo(1L);
        assertThat(holding.getAvailableQuantity()).isEqualTo(9L);
    }

    @Test
    @DisplayName("묶인 수량보다 많이 풀면 RESERVED_QUANTITY_EXCEEDED 예외가 발생한다")
    void releaseMoreThanReserved_throws() {
        Holding holding = holdingOf(10L);
        holding.reserve(4L);

        assertErrorCode(() -> holding.release(5L), ErrorCode.RESERVED_QUANTITY_EXCEEDED);
    }

    @Test
    @DisplayName("매도가 체결되면 묶인 수량과 보유 수량이 함께 줄어든다")
    void settleSell() {
        Holding holding = holdingOf(10L);
        holding.reserve(4L);

        holding.settleSell(3L);

        assertThat(holding.getQuantity()).isEqualTo(7L);
        assertThat(holding.getReservedQuantity()).isEqualTo(1L);
        assertThat(holding.getAvailableQuantity()).isEqualTo(6L);
    }

    @ParameterizedTest
    @ValueSource(longs = {0L, -1L})
    @DisplayName("수량이 0 이하이면 INVALID_HOLDING_QUANTITY 예외가 발생한다")
    void nonPositiveQuantity_throws(long quantity) {
        Holding holding = holdingOf(10L);
        holding.reserve(5L);

        assertErrorCode(() -> holding.add(quantity), ErrorCode.INVALID_HOLDING_QUANTITY);
        assertErrorCode(() -> holding.reserve(quantity), ErrorCode.INVALID_HOLDING_QUANTITY);
        assertErrorCode(() -> holding.release(quantity), ErrorCode.INVALID_HOLDING_QUANTITY);
        assertErrorCode(() -> holding.settleSell(quantity), ErrorCode.INVALID_HOLDING_QUANTITY);
    }

    private Holding holdingOf(long quantity) {
        Holding holding = Holding.open(account, STOCK_CODE);
        holding.add(quantity);
        return holding;
    }

    private static void assertErrorCode(ThrowingCallable callable, ErrorCode errorCode) {
        assertThatThrownBy(callable)
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(errorCode));
    }
}
