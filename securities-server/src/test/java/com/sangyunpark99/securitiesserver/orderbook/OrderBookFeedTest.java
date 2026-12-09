package com.sangyunpark99.securitiesserver.orderbook;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sangyunpark99.common.OrderBookSnapshot;
import com.sangyunpark99.common.OrderBookUpdate;
import com.sangyunpark99.common.OrderSide;
import com.sangyunpark99.common.PriceLevel;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

class OrderBookFeedTest {

    private static final String SNAPSHOT = """
            event:snapshot
            data:{"stockCode":"005930","seq":1,"bids":[{"side":"BUY","price":10000,"quantity":10}],"asks":[]}

            """;

    private final OrderBookRelay relay = mock(OrderBookRelay.class);
    private final AtomicInteger connections = new AtomicInteger();

    private HttpServer server;
    private OrderBookFeed feed;

    @AfterEach
    void tearDown() {
        if (feed != null) {
            feed.stop();
        }
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    @DisplayName("연결하면 초기화 후 스냅샷과 이어지는 증분을 전달한다")
    void snapshotThenUpdate_relayed() throws Exception {
        start(SNAPSHOT + update(2L));

        verify(relay, timeout(1_000).atLeastOnce()).reset();
        verify(relay, timeout(1_000).atLeastOnce()).onSnapshot(new OrderBookSnapshot("005930", 1L,
                List.of(new PriceLevel(OrderSide.BUY, 10_000L, 10L)), List.of()));
        verify(relay, timeout(1_000).atLeastOnce()).onUpdate(new OrderBookUpdate("005930", 2L,
                List.of(new PriceLevel(OrderSide.SELL, 10_100L, 5L))));
    }

    @Test
    @DisplayName("seq가 건너뛰면 그 증분을 전달하지 않고 다시 연결한다")
    void seqGap_reconnects() throws Exception {
        start(SNAPSHOT + update(3L));

        verify(relay, timeout(1_000).atLeastOnce()).onSnapshot(any());
        awaitConnections(2);

        assertThat(connections.get()).isGreaterThanOrEqualTo(2);
        verify(relay, never()).onUpdate(any());
    }

    private void start(String body) throws Exception {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/orderbook/stream", exchange -> {
            connections.incrementAndGet();
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "text/event-stream");
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();

        feed = new OrderBookFeed("http://localhost:" + server.getAddress().getPort(), relay, new ObjectMapper());
        feed.start();
    }

    private void awaitConnections(int expected) throws InterruptedException {
        long deadline = System.nanoTime() + Duration.ofSeconds(3).toNanos();
        while (connections.get() < expected && System.nanoTime() < deadline) {
            Thread.sleep(20);
        }
    }

    private static String update(long seq) {
        return """
                event:update
                data:{"stockCode":"005930","seq":%d,"changes":[{"side":"SELL","price":10100,"quantity":5}]}

                """.formatted(seq);
    }
}
