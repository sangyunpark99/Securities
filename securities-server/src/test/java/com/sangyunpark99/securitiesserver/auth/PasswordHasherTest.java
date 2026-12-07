package com.sangyunpark99.securitiesserver.auth;

import com.sangyunpark99.securitiesserver.exception.BusinessException;
import com.sangyunpark99.securitiesserver.exception.ErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PasswordHasherTest {

    private final PasswordHasher passwordHasher = new PasswordHasher();

    @Test
    @DisplayName("해시한 값은 원래 비밀번호와 다르고, 원래 비밀번호와 비교하면 일치한다")
    void hash_matchesOriginal() {
        String hashed = passwordHasher.hash("password123");

        assertThat(hashed).isNotEqualTo("password123");
        assertThat(passwordHasher.matches("password123", hashed)).isTrue();
    }

    @Test
    @DisplayName("다른 비밀번호와 비교하면 일치하지 않는다")
    void differentPassword_notMatches() {
        String hashed = passwordHasher.hash("password123");

        assertThat(passwordHasher.matches("password124", hashed)).isFalse();
    }

    @Test
    @DisplayName("같은 비밀번호도 해시할 때마다 결과가 다르다")
    void samePassword_differentHashes() {
        String first = passwordHasher.hash("password123");
        String second = passwordHasher.hash("password123");

        assertThat(first).isNotEqualTo(second);
        assertThat(passwordHasher.matches("password123", first)).isTrue();
        assertThat(passwordHasher.matches("password123", second)).isTrue();
    }

    @Test
    @DisplayName("72바이트인 비밀번호는 해시할 수 있다")
    void seventyTwoBytes_hashed() {
        String password = "a".repeat(72);

        assertThatNoException().isThrownBy(() -> passwordHasher.hash(password));
    }

    @Test
    @DisplayName("72바이트를 넘으면 글자 수가 72자 이하여도 PASSWORD_TOO_LONG 예외가 발생한다")
    void overSeventyTwoBytes_throws() {
        String password = "가".repeat(25);

        assertThat(password).hasSizeLessThanOrEqualTo(72);
        assertThatThrownBy(() -> passwordHasher.hash(password))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.PASSWORD_TOO_LONG));
    }
}
