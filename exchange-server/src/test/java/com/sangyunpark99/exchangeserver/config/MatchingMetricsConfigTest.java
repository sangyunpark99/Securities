package com.sangyunpark99.exchangeserver.config;

import com.sangyunpark99.common.OrderSide;
import com.sangyunpark99.common.OrderType;
import com.sangyunpark99.exchangeserver.order.OrderCommand;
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

    @Test
    @DisplayName("큐에서 거부된 주문 수가 워커별로 쌓인다")
    void rejectedCounterPerWorker() {
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        new MatchingMetricsConfig().matchingWorkerMetrics(orderRouter).bindTo(registry);
        orderRouter.shutdown();

        orderRouter.route(new OrderCommand(1L, "005930", OrderSide.BUY, OrderType.LIMIT, 70_000L, 1L, 1L, System.currentTimeMillis()));

        double rejected = registry.find("matching.worker.queue.rejected").functionCounters().stream()
                .mapToDouble(counter -> counter.count())
                .sum();
        assertThat(rejected).isEqualTo(1.0);
    }
}
