package com.sangyunpark99.exchangeserver.order;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;

class ResponseDelayTest {

    @Test
    @DisplayName("지연이 0이면 받은 future를 그대로 돌려준다")
    void zeroDelay_sameFuture() {
        CompletableFuture<String> future = CompletableFuture.completedFuture("trades");

        assertThat(new ResponseDelay(Duration.ZERO).apply(future)).isSameAs(future);
    }

    @Test
    @DisplayName("지연이 있으면 결과는 같고 그 시간만큼 늦게 완료된다")
    void delay_completesLater() {
        CompletableFuture<String> future = CompletableFuture.completedFuture("trades");
        long start = System.nanoTime();

        CompletableFuture<String> delayed = new ResponseDelay(Duration.ofMillis(200)).apply(future);

        assertThat(delayed.isDone()).isFalse();
        assertThat(delayed.join()).isEqualTo("trades");
        assertThat(Duration.ofNanos(System.nanoTime() - start)).isGreaterThanOrEqualTo(Duration.ofMillis(200));
    }
}
