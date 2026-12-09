package com.sangyunpark99.securitiesserver.notification;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import static org.assertj.core.api.Assertions.assertThatCode;

class NotificationEmittersTest {

    private final NotificationEmitters notificationEmitters = new NotificationEmitters();

    @Test
    @DisplayName("연결이 없는 사용자에게 보내면 아무 일도 일어나지 않는다")
    void send_noConnection_ignored() {
        assertThatCode(() -> notificationEmitters.send(1L, "trade", "data"))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("이미 끝난 연결로 보내도 예외를 밖으로 던지지 않는다")
    void send_completedEmitter_swallowed() {
        SseEmitter emitter = notificationEmitters.connect(1L);
        emitter.complete();

        assertThatCode(() -> notificationEmitters.send(1L, "trade", "data"))
                .doesNotThrowAnyException();
    }
}
