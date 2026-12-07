package com.sangyunpark99.securitiesserver.account;

import com.sangyunpark99.securitiesserver.exception.BusinessException;
import com.sangyunpark99.securitiesserver.exception.ErrorCode;
import com.sangyunpark99.securitiesserver.user.User;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AccountTest {

    private static final String ACCOUNT_NUMBER = "1234-5678";

    private final User user = User.create("user@example.com", "홍길동", "password");

    @Test
    @DisplayName("계좌를 개설하면 소유자와 계좌 번호가 설정되고 잔고는 0으로 시작한다")
    void open_startsWithZeroBalance() {
        Account account = Account.open(user, ACCOUNT_NUMBER);

        assertThat(account.getUser()).isSameAs(user);
        assertThat(account.getAccountNumber()).isEqualTo(ACCOUNT_NUMBER);
        assertThat(account.getBalance()).isZero();
        assertThat(account.getReserved()).isZero();
        assertThat(account.getAvailable()).isZero();
        assertThat(account.getCreatedAt()).isNotNull();
    }

    @Test
    @DisplayName("소유자 없이 계좌를 개설하면 ACCOUNT_OWNER_REQUIRED 예외가 발생한다")
    void nullUser_throws() {
        assertThatThrownBy(() -> Account.open(null, ACCOUNT_NUMBER))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.ACCOUNT_OWNER_REQUIRED));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t"})
    @DisplayName("계좌 번호가 비어 있으면 INVALID_ACCOUNT_NUMBER 예외가 발생한다")
    void blankAccountNumber_throws(String accountNumber) {
        assertThatThrownBy(() -> Account.open(user, accountNumber))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_ACCOUNT_NUMBER));
    }

    @Test
    @DisplayName("소유자와 계좌 번호가 모두 없으면 소유자부터 검사한다")
    void bothMissing_ownerCheckedFirst() {
        assertThatThrownBy(() -> Account.open(null, ""))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.ACCOUNT_OWNER_REQUIRED));
    }

    @Test
    @DisplayName("입금하면 잔고와 주문 가능 금액이 입금액만큼 늘어난다")
    void deposit_increasesBalance() {
        Account account = Account.open(user, ACCOUNT_NUMBER);

        account.deposit(10_000L);
        account.deposit(5_000L);

        assertThat(account.getBalance()).isEqualTo(15_000L);
        assertThat(account.getAvailable()).isEqualTo(15_000L);
        assertThat(account.getReserved()).isZero();
    }

    @ParameterizedTest
    @ValueSource(longs = {0L, -1L, -10_000L})
    @DisplayName("입금액이 0 이하이면 INVALID_DEPOSIT_AMOUNT 예외가 발생하고 잔고는 그대로다")
    void nonPositiveAmount_throws(long amount) {
        Account account = Account.open(user, ACCOUNT_NUMBER);
        account.deposit(1_000L);

        assertThatThrownBy(() -> account.deposit(amount))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_DEPOSIT_AMOUNT));
        assertThat(account.getBalance()).isEqualTo(1_000L);
    }

    @Test
    @DisplayName("입금 후 잔고가 long 범위를 넘으면 BALANCE_LIMIT_EXCEEDED 예외가 발생하고 잔고는 그대로다")
    void overflow_throws() {
        Account account = Account.open(user, ACCOUNT_NUMBER);
        account.deposit(Long.MAX_VALUE);

        assertThatThrownBy(() -> account.deposit(1L))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.BALANCE_LIMIT_EXCEEDED));
        assertThat(account.getBalance()).isEqualTo(Long.MAX_VALUE);
    }

    @Test
    @DisplayName("금액을 묶으면 주문 가능 금액이 줄고 잔고는 그대로다")
    void reserve_decreasesAvailable() {
        Account account = Account.open(user, ACCOUNT_NUMBER);
        account.deposit(100_000L);

        account.reserve(70_000L);

        assertThat(account.getBalance()).isEqualTo(100_000L);
        assertThat(account.getReserved()).isEqualTo(70_000L);
        assertThat(account.getAvailable()).isEqualTo(30_000L);
    }

    @Test
    @DisplayName("주문 가능 금액보다 많이 묶으면 INSUFFICIENT_BALANCE 예외가 발생하고 아무것도 바뀌지 않는다")
    void reserveOverAvailable_throws() {
        Account account = Account.open(user, ACCOUNT_NUMBER);
        account.deposit(100_000L);
        account.reserve(70_000L);

        assertThatThrownBy(() -> account.reserve(30_001L))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INSUFFICIENT_BALANCE));
        assertThat(account.getReserved()).isEqualTo(70_000L);
    }

    @Test
    @DisplayName("묶인 금액을 풀면 주문 가능 금액이 돌아온다")
    void release_restoresAvailable() {
        Account account = Account.open(user, ACCOUNT_NUMBER);
        account.deposit(100_000L);
        account.reserve(70_000L);

        account.release(70_000L);

        assertThat(account.getReserved()).isZero();
        assertThat(account.getAvailable()).isEqualTo(100_000L);
    }

    @Test
    @DisplayName("묶인 금액보다 많이 풀면 RESERVED_AMOUNT_EXCEEDED 예외가 발생한다")
    void releaseOverReserved_throws() {
        Account account = Account.open(user, ACCOUNT_NUMBER);
        account.deposit(100_000L);
        account.reserve(10_000L);

        assertThatThrownBy(() -> account.release(10_001L))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.RESERVED_AMOUNT_EXCEEDED));
    }

    @Test
    @DisplayName("매수 체결을 정산하면 묶인 금액이 풀리고 실제 체결 금액만 잔고에서 빠진다")
    void settleBuy_releasesAndDeducts() {
        Account account = Account.open(user, ACCOUNT_NUMBER);
        account.deposit(100_000L);
        account.reserve(70_000L);

        account.settleBuy(70_000L, 69_000L);

        assertThat(account.getReserved()).isZero();
        assertThat(account.getBalance()).isEqualTo(31_000L);
        assertThat(account.getAvailable()).isEqualTo(31_000L);
    }

    @Test
    @DisplayName("매도 체결을 정산하면 체결 금액만큼 잔고가 늘어난다")
    void settleSell_addsProceeds() {
        Account account = Account.open(user, ACCOUNT_NUMBER);

        account.settleSell(70_000L);

        assertThat(account.getBalance()).isEqualTo(70_000L);
    }

    @ParameterizedTest
    @ValueSource(longs = {0L, -1L})
    @DisplayName("묶거나 푸는 금액이 0 이하이면 INVALID_AMOUNT 예외가 발생한다")
    void nonPositiveReserveOrRelease_throws(long amount) {
        Account account = Account.open(user, ACCOUNT_NUMBER);
        account.deposit(100_000L);

        assertThatThrownBy(() -> account.reserve(amount))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_AMOUNT));
        assertThatThrownBy(() -> account.release(amount))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_AMOUNT));
    }
}
