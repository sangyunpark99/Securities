package com.sangyunpark99.securitiesserver.orderbook;

import com.sangyunpark99.common.OrderBookMirror;
import com.sangyunpark99.common.OrderBookSnapshot;
import com.sangyunpark99.common.OrderBookUpdate;
import jakarta.annotation.PreDestroy;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.Duration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Component
public class OrderBookRelay {

    private static final long TIMEOUT_MILLIS = Duration.ofMinutes(30).toMillis();

    private final ExecutorService executor = Executors.newSingleThreadExecutor(
            runnable -> new Thread(runnable, "orderbook-relay"));
    private final Map<String, OrderBookMirror> books = new HashMap<>();
    private final Set<SseEmitter> emitters = new HashSet<>();

    public void reset() {
        executor.execute(() -> {
            books.clear();
            broadcast("reset", "");
        });
    }

    public void onSnapshot(OrderBookSnapshot snapshot) {
        executor.execute(() -> {
            books.put(snapshot.stockCode(), OrderBookMirror.from(snapshot));
            broadcast("snapshot", snapshot);
        });
    }

    public void onUpdate(OrderBookUpdate update) {
        executor.execute(() -> {
            books.computeIfAbsent(update.stockCode(), OrderBookMirror::new).apply(update);
            broadcast("update", update);
        });
    }

    public SseEmitter subscribe() {
        SseEmitter emitter = new SseEmitter(TIMEOUT_MILLIS);
        emitter.onCompletion(() -> executor.execute(() -> emitters.remove(emitter)));
        emitter.onTimeout(emitter::complete);
        emitter.onError(e -> executor.execute(() -> emitters.remove(emitter)));

        executor.execute(() -> {
            emitters.add(emitter);
            for (OrderBookMirror book : books.values()) {
                if (!send(emitter, "snapshot", book.snapshot())) {
                    return;
                }
            }
        });
        return emitter;
    }

    @PreDestroy
    public void shutdown() {
        executor.shutdown();
    }

    private void broadcast(String name, Object data) {
        for (SseEmitter emitter : List.copyOf(emitters)) {
            send(emitter, name, data);
        }
    }

    private boolean send(SseEmitter emitter, String name, Object data) {
        try {
            emitter.send(SseEmitter.event().name(name).data(data));
            return true;
        } catch (IOException | IllegalStateException e) {
            emitters.remove(emitter);
            return false;
        }
    }
}
