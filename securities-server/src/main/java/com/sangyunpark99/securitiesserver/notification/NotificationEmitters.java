package com.sangyunpark99.securitiesserver.notification;

import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter.SseEventBuilder;

import java.io.IOException;
import java.time.Duration;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class NotificationEmitters {

    private static final long TIMEOUT_MILLIS = Duration.ofMinutes(30).toMillis();

    private final Map<Long, Set<SseEmitter>> emitters = new ConcurrentHashMap<>();

    public SseEmitter connect(Long userId) {
        SseEmitter emitter = new SseEmitter(TIMEOUT_MILLIS);
        emitters.compute(userId, (id, set) -> {
            Set<SseEmitter> userEmitters = set == null ? ConcurrentHashMap.newKeySet() : set;
            userEmitters.add(emitter);
            return userEmitters;
        });
        emitter.onCompletion(() -> remove(userId, emitter));
        emitter.onTimeout(emitter::complete);
        emitter.onError(e -> remove(userId, emitter));

        send(userId, emitter, SseEmitter.event().name("connected").data("ok"));
        return emitter;
    }

    public void send(Long userId, String name, Object data) {
        for (SseEmitter emitter : emitters.getOrDefault(userId, Set.of())) {
            send(userId, emitter, SseEmitter.event().name(name).data(data));
        }
    }

    private void send(Long userId, SseEmitter emitter, SseEventBuilder event) {
        try {
            emitter.send(event);
        } catch (IOException | IllegalStateException e) {
            remove(userId, emitter);
        }
    }

    private void remove(Long userId, SseEmitter emitter) {
        emitters.computeIfPresent(userId, (id, set) -> {
            set.remove(emitter);
            return set.isEmpty() ? null : set;
        });
    }
}
