package com.sangyunpark99.exchangeserver.order;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

@Component
public class ResponseDelay {

    private final Duration delay;

    public ResponseDelay(@Value("${engine.response-delay:0ms}") Duration delay) {
        this.delay = delay;
    }

    public <T> CompletableFuture<T> apply(CompletableFuture<T> future) {
        if (delay.isZero() || delay.isNegative()) {
            return future;
        }
        return future.thenApplyAsync(Function.identity(),
                CompletableFuture.delayedExecutor(delay.toMillis(), TimeUnit.MILLISECONDS));
    }
}
