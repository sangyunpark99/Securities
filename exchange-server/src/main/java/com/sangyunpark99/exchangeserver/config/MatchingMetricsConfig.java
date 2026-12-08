package com.sangyunpark99.exchangeserver.config;

import com.sangyunpark99.exchangeserver.order.MatchingWorker;
import com.sangyunpark99.exchangeserver.order.OrderRouter;
import io.micrometer.core.instrument.FunctionCounter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.binder.MeterBinder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class MatchingMetricsConfig {

    @Bean
    public MeterBinder matchingWorkerMetrics(OrderRouter orderRouter) {
        return registry -> {
            for (MatchingWorker worker : orderRouter.workers()) {
                Gauge.builder("matching.worker.queue.size", worker, MatchingWorker::queueSize)
                        .description("매칭 워커 큐에서 기다리는 주문 수")
                        .tag("worker", worker.name())
                        .register(registry);
                FunctionCounter.builder("matching.worker.queue.rejected", worker, MatchingWorker::rejectedCount)
                        .description("매칭 워커 큐가 가득 차 거부된 주문 수")
                        .tag("worker", worker.name())
                        .register(registry);
            }
        };
    }
}
