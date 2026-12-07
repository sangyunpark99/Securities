package com.sangyunpark99.securitiesserver.user;

import com.sangyunpark99.securitiesserver.exception.BusinessException;
import com.sangyunpark99.securitiesserver.exception.ErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class UserTest {

    private static final String EMAIL = "user@example.com";
    private static final String NAME = "홍길동";
    private static final String PASSWORD = "password";

    @Test
    @DisplayName("이메일, 이름, 비밀번호가 모두 있으면 사용자를 만들 수 있다")
    void validValues_created() {
        assertThatNoException().isThrownBy(() -> User.create(EMAIL, NAME, PASSWORD));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t"})
    @DisplayName("이메일이 비어 있으면 INVALID_EMAIL 예외가 발생한다")
    void blankEmail_throws(String email) {
        assertThatThrownBy(() -> User.create(email, NAME, PASSWORD))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_EMAIL));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t"})
    @DisplayName("이름이 비어 있으면 INVALID_NAME 예외가 발생한다")
    void blankName_throws(String name) {
        assertThatThrownBy(() -> User.create(EMAIL, name, PASSWORD))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_NAME));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t"})
    @DisplayName("비밀번호가 비어 있으면 INVALID_PASSWORD 예외가 발생한다")
    void blankPassword_throws(String password) {
        assertThatThrownBy(() -> User.create(EMAIL, NAME, password))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_PASSWORD));
    }

    @Test
    @DisplayName("여러 값이 비어 있으면 이메일부터 검사한다")
    void multipleBlank_emailCheckedFirst() {
        assertThatThrownBy(() -> User.create("", "", ""))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_EMAIL));
    }
}
