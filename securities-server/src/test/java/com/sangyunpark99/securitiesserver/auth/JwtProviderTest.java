package com.sangyunpark99.securitiesserver.auth;

import com.sangyunpark99.securitiesserver.exception.BusinessException;
import com.sangyunpark99.securitiesserver.exception.ErrorCode;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtProviderTest {

    private static final String SECRET = Base64.getEncoder().encodeToString(new byte[32]);
    private static final String OTHER_SECRET = Base64.getEncoder().encodeToString("other-secret-key-for-jwt-testing".getBytes());

    private final JwtProvider jwtProvider = new JwtProvider(SECRET, Duration.ofHours(1));

    @Test
    @DisplayName("발급한 토큰에서 사용자 ID를 다시 꺼낼 수 있다")
    void issueAndParse() {
        String token = jwtProvider.issue(42L);

        assertThat(jwtProvider.parseUserId(token)).isEqualTo(42L);
    }

    @Test
    @DisplayName("만료된 토큰이면 INVALID_TOKEN 예외가 발생한다")
    void expired_throws() {
        Clock twoHoursAgo = Clock.fixed(Instant.now().minus(Duration.ofHours(2)), ZoneOffset.UTC);
        JwtProvider pastProvider = new JwtProvider(SECRET, Duration.ofHours(1), twoHoursAgo);
        String token = pastProvider.issue(42L);

        assertInvalidToken(() -> jwtProvider.parseUserId(token));
    }

    @Test
    @DisplayName("다른 키로 서명된 토큰이면 INVALID_TOKEN 예외가 발생한다")
    void otherKey_throws() {
        String token = new JwtProvider(OTHER_SECRET, Duration.ofHours(1)).issue(42L);

        assertInvalidToken(() -> jwtProvider.parseUserId(token));
    }

    @Test
    @DisplayName("서명 부분이 바뀐 토큰이면 INVALID_TOKEN 예외가 발생한다")
    void tampered_throws() {
        String token = jwtProvider.issue(42L);
        String tampered = token.substring(0, token.length() - 2) + (token.endsWith("AA") ? "BB" : "AA");

        assertInvalidToken(() -> jwtProvider.parseUserId(tampered));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "not-a-jwt", "a.b.c"})
    @DisplayName("JWT 형식이 아니면 INVALID_TOKEN 예외가 발생한다")
    void malformed_throws(String token) {
        assertInvalidToken(() -> jwtProvider.parseUserId(token));
    }

    private static void assertInvalidToken(ThrowingCallable callable) {
        assertThatThrownBy(callable)
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_TOKEN));
    }
}
