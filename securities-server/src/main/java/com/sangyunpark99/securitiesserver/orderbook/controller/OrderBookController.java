package com.sangyunpark99.securitiesserver.orderbook.controller;

import com.sangyunpark99.securitiesserver.orderbook.OrderBookRelay;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequiredArgsConstructor
public class OrderBookController {

    private final OrderBookRelay orderBookRelay;

    @GetMapping(value = "/orderbook/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream() {
        return orderBookRelay.subscribe();
    }
}
