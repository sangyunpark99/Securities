package com.sangyunpark99.securitiesserver.account;

import com.sangyunpark99.securitiesserver.account.AccountService.DepositResult;
import com.sangyunpark99.securitiesserver.account.repository.AccountRepository;
import com.sangyunpark99.securitiesserver.exception.BusinessException;
import com.sangyunpark99.securitiesserver.exception.ErrorCode;
import com.sangyunpark99.securitiesserver.user.User;
import com.sangyunpark99.securitiesserver.user.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
class AccountServiceTest {

    @Autowired
    private AccountService accountService;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private UserRepository userRepository;

    private Long userId;
    private Long accountId;

    @BeforeEach
    void setUp() {
        User user = userRepository.save(User.create("user@example.com", "홍길동", "hashed-password"));
        userId = user.getId();
        accountId = accountRepository.save(Account.open(user, "110-1234-5678")).getId();
    }

    @AfterEach
    void tearDown() {
        accountRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    @DisplayName("입금하면 사용자의 계좌 ID와 바뀐 잔고를 돌려주고 DB에도 저장된다")
    void deposit_savedToDatabase() {
        DepositResult result = accountService.deposit(userId, 10_000L);

        assertThat(result.accountId()).isEqualTo(accountId);
        assertThat(result.balance()).isEqualTo(10_000L);
        assertThat(accountRepository.findById(accountId).orElseThrow().getBalance()).isEqualTo(10_000L);
    }

    @Test
    @DisplayName("여러 번 입금하면 잔고가 누적된다")
    void depositTwice_accumulates() {
        accountService.deposit(userId, 10_000L);
        DepositResult result = accountService.deposit(userId, 5_000L);

        assertThat(result.balance()).isEqualTo(15_000L);
        assertThat(accountRepository.findById(accountId).orElseThrow().getBalance()).isEqualTo(15_000L);
    }

    @Test
    @DisplayName("계좌가 없는 사용자가 입금하면 ACCOUNT_NOT_FOUND 예외가 발생한다")
    void unknownAccount_throws() {
        assertThatThrownBy(() -> accountService.deposit(userId + 1000, 10_000L))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.ACCOUNT_NOT_FOUND));
    }

    @Test
    @DisplayName("입금액이 잘못되면 잔고는 DB에서도 바뀌지 않는다")
    void invalidAmount_notSaved() {
        accountService.deposit(userId, 10_000L);

        assertThatThrownBy(() -> accountService.deposit(userId, 0L))
                .isInstanceOf(BusinessException.class);
        assertThat(accountRepository.findById(accountId).orElseThrow().getBalance()).isEqualTo(10_000L);
    }
}
