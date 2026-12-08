package com.sangyunpark99.securitiesserver.config;

import com.sangyunpark99.securitiesserver.order.OrderStatus;
import com.sangyunpark99.securitiesserver.order.repository.OrderRepository;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

class OrderMetricsConfigTest {

    @Test
    @DisplayName("PENDING_NEW 주문 수를 지표로 보여준다")
    void pendingNewGauge() {
        OrderRepository orderRepository = mock(OrderRepository.class);
        given(orderRepository.countByStatus(OrderStatus.PENDING_NEW)).willReturn(3L);
        SimpleMeterRegistry registry = new SimpleMeterRegistry();

        new OrderMetricsConfig().pendingOrderMetrics(orderRepository).bindTo(registry);

        assertThat(registry.get("orders.pending.new").gauge().value()).isEqualTo(3.0);
    }
}
