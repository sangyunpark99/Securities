package com.sangyunpark99.exchangeserver.config;

import com.sangyunpark99.exchangeserver.order.OrderRouter;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class MatchingMetricsConfigTest {

    private final OrderRouter orderRouter = new OrderRouter(2, 10);

    @AfterEach
    void tearDown() {
        orderRouter.shutdown();
    }

    @Test
    @DisplayName("매칭 워커마다 큐 길이 지표가 등록된다")
    void queueSizeGaugePerWorker() {
        SimpleMeterRegistry registry = new SimpleMeterRegistry();

        new MatchingMetricsConfig().matchingWorkerMetrics(orderRouter).bindTo(registry);

        assertThat(registry.get("matching.worker.queue.size").tag("worker", "matching-worker-0").gauge().value()).isZero();
        assertThat(registry.get("matching.worker.queue.size").tag("worker", "matching-worker-1").gauge().value()).isZero();
    }
}
