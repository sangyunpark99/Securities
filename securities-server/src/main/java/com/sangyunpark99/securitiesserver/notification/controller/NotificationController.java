package com.sangyunpark99.securitiesserver.notification.controller;

import com.sangyunpark99.securitiesserver.auth.JwtAuthenticationFilter;
import com.sangyunpark99.securitiesserver.notification.NotificationEmitters;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequiredArgsConstructor
public class NotificationController {

    private final NotificationEmitters notificationEmitters;

    @GetMapping(value = "/notifications/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(@RequestAttribute(JwtAuthenticationFilter.USER_ID_ATTRIBUTE) Long userId) {
        return notificationEmitters.connect(userId);
    }
}
