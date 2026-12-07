package com.sangyunpark99.securitiesserver.auth;

import com.sangyunpark99.securitiesserver.account.Account;
import com.sangyunpark99.securitiesserver.account.AccountNumberGenerator;
import com.sangyunpark99.securitiesserver.account.repository.AccountRepository;
import com.sangyunpark99.securitiesserver.auth.AuthService.SignUpResult;
import com.sangyunpark99.securitiesserver.exception.BusinessException;
import com.sangyunpark99.securitiesserver.exception.ErrorCode;
import com.sangyunpark99.securitiesserver.user.User;
import com.sangyunpark99.securitiesserver.user.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;

@SpringBootTest
class AuthServiceTest {

    private static final String EMAIL = "user@example.com";
    private static final String NAME = "홍길동";
    private static final String PASSWORD = "password123";

    @Autowired
    private AuthService authService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private PasswordHasher passwordHasher;

    @Autowired
    private JwtProvider jwtProvider;

    @MockitoBean
    private AccountNumberGenerator accountNumberGenerator;

    @AfterEach
    void tearDown() {
        accountRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    @DisplayName("가입하면 사용자와 잔고 0인 계좌가 함께 저장된다")
    void signUp_savesUserAndAccount() {
        given(accountNumberGenerator.generate()).willReturn("110-1234-5678");

        SignUpResult result = authService.signUp(EMAIL, NAME, PASSWORD);

        User user = userRepository.findById(result.userId()).orElseThrow();
        assertThat(user.getEmail()).isEqualTo(EMAIL);
        assertThat(user.getName()).isEqualTo(NAME);

        Account account = accountRepository.findAll().get(0);
        assertThat(account.getAccountNumber()).isEqualTo("110-1234-5678").isEqualTo(result.accountNumber());
        assertThat(account.getBalance()).isZero();
        assertThat(account.getReserved()).isZero();
    }

    @Test
    @DisplayName("비밀번호는 해시되어 저장된다")
    void signUp_passwordHashed() {
        given(accountNumberGenerator.generate()).willReturn("110-1234-5678");

        SignUpResult result = authService.signUp(EMAIL, NAME, PASSWORD);

        User user = userRepository.findById(result.userId()).orElseThrow();
        assertThat(user.getPassword()).isNotEqualTo(PASSWORD);
        assertThat(passwordHasher.matches(PASSWORD, user.getPassword())).isTrue();
    }

    @Test
    @DisplayName("이미 가입된 이메일이면 DUPLICATE_EMAIL 예외가 발생하고 새로 저장되지 않는다")
    void duplicateEmail_throws() {
        given(accountNumberGenerator.generate()).willReturn("110-1234-5678", "110-8765-4321");
        authService.signUp(EMAIL, NAME, PASSWORD);

        assertThatThrownBy(() -> authService.signUp(EMAIL, "김철수", PASSWORD))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.DUPLICATE_EMAIL));
        assertThat(userRepository.count()).isEqualTo(1);
        assertThat(accountRepository.count()).isEqualTo(1);
    }

    @Test
    @DisplayName("계좌 개설에 실패하면 사용자 저장도 함께 취소된다")
    void accountFailure_rollsBackUser() {
        given(accountNumberGenerator.generate())
                .willThrow(new BusinessException(ErrorCode.ACCOUNT_NUMBER_GENERATION_FAILED));

        assertThatThrownBy(() -> authService.signUp(EMAIL, NAME, PASSWORD))
                .isInstanceOf(BusinessException.class);
        assertThat(userRepository.count()).isZero();
        assertThat(accountRepository.count()).isZero();
    }

    @Test
    @DisplayName("이메일과 비밀번호가 맞으면 사용자 ID가 담긴 토큰을 발급한다")
    void login_issuesToken() {
        given(accountNumberGenerator.generate()).willReturn("110-1234-5678");
        SignUpResult signUp = authService.signUp(EMAIL, NAME, PASSWORD);

        String token = authService.login(EMAIL, PASSWORD);

        assertThat(jwtProvider.parseUserId(token)).isEqualTo(signUp.userId());
    }

    @Test
    @DisplayName("비밀번호가 틀리면 INVALID_CREDENTIALS 예외가 발생한다")
    void login_wrongPassword_throws() {
        given(accountNumberGenerator.generate()).willReturn("110-1234-5678");
        authService.signUp(EMAIL, NAME, PASSWORD);

        assertThatThrownBy(() -> authService.login(EMAIL, "wrong-password"))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_CREDENTIALS));
    }

    @Test
    @DisplayName("가입하지 않은 이메일이면 비밀번호가 틀린 경우와 같은 INVALID_CREDENTIALS 예외가 발생한다")
    void login_unknownEmail_throws() {
        assertThatThrownBy(() -> authService.login("nobody@example.com", PASSWORD))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_CREDENTIALS));
    }
}
