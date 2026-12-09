package com.sangyunpark99.exchangeserver.config;

import com.sangyunpark99.exchangeserver.order.OrderRouter;
import com.sangyunpark99.exchangeserver.orderbook.OrderBookPublisher;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class MatchingConfig {

    @Value("${engine.worker-count}")
    private int workerCount;

    @Bean
    public OrderRouter orderRouter(OrderBookPublisher orderBookPublisher) {
        return new OrderRouter(workerCount, 1_000, orderBookPublisher::publish);
    }
}
