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
    @DisplayName("PENDING_NEW 주문 수를 거래소 수신 확인 여부로 나눠 보여준다")
    void pendingNewGaugeByExchangeReceived() {
        OrderRepository orderRepository = mock(OrderRepository.class);
        given(orderRepository.countByStatusAndExchangeReceivedAtIsNull(OrderStatus.PENDING_NEW)).willReturn(3L);
        given(orderRepository.countByStatusAndExchangeReceivedAtIsNotNull(OrderStatus.PENDING_NEW)).willReturn(2L);
        SimpleMeterRegistry registry = new SimpleMeterRegistry();

        new OrderMetricsConfig().pendingOrderMetrics(orderRepository).bindTo(registry);

        assertThat(registry.get("orders.pending.new").tag("exchange_received", "false").gauge().value()).isEqualTo(3.0);
        assertThat(registry.get("orders.pending.new").tag("exchange_received", "true").gauge().value()).isEqualTo(2.0);
    }
}
