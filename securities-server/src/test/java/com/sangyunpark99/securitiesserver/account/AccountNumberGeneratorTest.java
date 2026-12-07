package com.sangyunpark99.securitiesserver.account;

import com.sangyunpark99.securitiesserver.account.repository.AccountRepository;
import com.sangyunpark99.securitiesserver.exception.BusinessException;
import com.sangyunpark99.securitiesserver.exception.ErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

class AccountNumberGeneratorTest {

    private final AccountRepository accountRepository = mock(AccountRepository.class);
    private final AccountNumberGenerator generator = new AccountNumberGenerator(accountRepository);

    @Test
    @DisplayName("계좌 번호는 000-0000-0000 형식이다")
    void generate_format() {
        given(accountRepository.existsByAccountNumber(anyString())).willReturn(false);

        String accountNumber = generator.generate();

        assertThat(accountNumber).matches("\\d{3}-\\d{4}-\\d{4}");
    }

    @Test
    @DisplayName("이미 있는 번호가 나오면 다시 생성한다")
    void duplicated_retries() {
        given(accountRepository.existsByAccountNumber(anyString())).willReturn(true, true, false);

        String accountNumber = generator.generate();

        assertThat(accountNumber).matches("\\d{3}-\\d{4}-\\d{4}");
        verify(accountRepository, times(3)).existsByAccountNumber(anyString());
    }

    @Test
    @DisplayName("5번 연속 중복되면 ACCOUNT_NUMBER_GENERATION_FAILED 예외가 발생한다")
    void alwaysDuplicated_throws() {
        given(accountRepository.existsByAccountNumber(anyString())).willReturn(true);

        assertThatThrownBy(generator::generate)
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.ACCOUNT_NUMBER_GENERATION_FAILED));
        verify(accountRepository, times(5)).existsByAccountNumber(anyString());
    }
}
