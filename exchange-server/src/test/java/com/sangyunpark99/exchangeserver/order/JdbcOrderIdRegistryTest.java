package com.sangyunpark99.exchangeserver.order;

import com.sangyunpark99.exchangeserver.exception.ErrorCode;
import com.sangyunpark99.exchangeserver.exception.OrderException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.JdbcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.mock;

@JdbcTest
@Import(JdbcOrderIdRegistry.class)
class JdbcOrderIdRegistryTest {

    @Autowired
    private JdbcOrderIdRegistry registry;

    @Test
    @DisplayName("처음 받는 주문 번호는 등록된다")
    void newOrderId_registered() {
        assertThat(registry.register(1L)).isTrue();
    }

    @Test
    @DisplayName("이미 등록된 주문 번호는 다시 등록되지 않는다")
    void duplicateOrderId_notRegistered() {
        registry.register(2L);

        assertThat(registry.register(2L)).isFalse();
    }

    @Test
    @DisplayName("DB에 저장하지 못하면 ORDER_STORAGE_FAILED 예외가 발생한다")
    void storageFailure_throws() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        willThrow(new DataAccessResourceFailureException("DB 연결 실패"))
                .given(jdbcTemplate).update(anyString(), any(Object[].class));

        assertThatThrownBy(() -> new JdbcOrderIdRegistry(jdbcTemplate).register(3L))
                .isInstanceOfSatisfying(OrderException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.ORDER_STORAGE_FAILED));
    }
}
