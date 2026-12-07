package com.sangyunpark99.exchangeserver.order;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.JdbcTest;
import org.springframework.context.annotation.Import;

import static org.assertj.core.api.Assertions.assertThat;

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
}
