package com.sangyunpark99.securitiesserver.config;

import com.sangyunpark99.securitiesserver.order.OrderStatus;
import com.sangyunpark99.securitiesserver.order.repository.OrderRepository;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.binder.MeterBinder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OrderMetricsConfig {

    @Bean
    public MeterBinder pendingOrderMetrics(OrderRepository orderRepository) {
        return registry -> {
            Gauge.builder("orders.pending.new", orderRepository,
                            repository -> repository.countByStatusAndExchangeReceivedAtIsNull(OrderStatus.PENDING_NEW))
                    .description("거래소 응답을 받지 못해 PENDING_NEW로 남은 주문 수")
                    .tag("exchange_received", "false")
                    .register(registry);
            Gauge.builder("orders.pending.new", orderRepository,
                            repository -> repository.countByStatusAndExchangeReceivedAtIsNotNull(OrderStatus.PENDING_NEW))
                    .description("거래소 응답을 받지 못해 PENDING_NEW로 남은 주문 수")
                    .tag("exchange_received", "true")
                    .register(registry);
        };
    }
}
