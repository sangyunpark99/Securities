package com.sangyunpark99.securitiesserver.orderbook;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sangyunpark99.common.OrderBookSnapshot;
import com.sangyunpark99.common.OrderBookUpdate;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.stream.Stream;

@Slf4j
@Component
@ConditionalOnProperty(name = "orderbook.feed.enabled", havingValue = "true", matchIfMissing = true)
public class OrderBookFeed {

    private static final Duration RECONNECT_DELAY = Duration.ofSeconds(1);

    private final URI streamUri;
    private final OrderBookRelay relay;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(1))
            .build();
    private final Map<String, Long> lastSeqs = new HashMap<>();
    private final Thread thread = new Thread(this::run, "orderbook-feed");

    private volatile boolean running = true;

    public OrderBookFeed(@Value("${exchange.base-url}") String baseUrl, OrderBookRelay relay, ObjectMapper objectMapper) {
        this.streamUri = URI.create(baseUrl + "/orderbook/stream");
        this.relay = relay;
        this.objectMapper = objectMapper;
        this.thread.setDaemon(true);
    }

    @PostConstruct
    public void start() {
        thread.start();
    }

    @PreDestroy
    public void stop() {
        running = false;
        thread.interrupt();
    }

    private void run() {
        while (running) {
            try {
                readStream();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            } catch (Exception e) {
                log.warn("호가 스트림 연결이 끊겼습니다. 다시 연결합니다: {}", e.getMessage());
            }

            try {
                Thread.sleep(RECONNECT_DELAY);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    private void readStream() throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(streamUri)
                .header("Accept", "text/event-stream")
                .GET()
                .build();
        HttpResponse<Stream<String>> response = httpClient.send(request, HttpResponse.BodyHandlers.ofLines());
        if (response.statusCode() != 200) {
            response.body().close();
            throw new IOException("호가 스트림 응답 코드 " + response.statusCode());
        }

        lastSeqs.clear();
        relay.reset();

        try (Stream<String> lines = response.body()) {
            String event = null;
            StringBuilder data = new StringBuilder();
            Iterator<String> iterator = lines.iterator();
            while (running && iterator.hasNext()) {
                String line = iterator.next();
                if (line.isEmpty()) {
                    if (event != null) {
                        dispatch(event, data.toString());
                    }
                    event = null;
                    data.setLength(0);
                } else if (line.startsWith("event:")) {
                    event = line.substring("event:".length()).trim();
                } else if (line.startsWith("data:")) {
                    data.append(line.substring("data:".length()).trim());
                }
            }
        }
    }

    private void dispatch(String event, String data) throws IOException {
        switch (event) {
            case "snapshot" -> {
                OrderBookSnapshot snapshot = objectMapper.readValue(data, OrderBookSnapshot.class);
                lastSeqs.put(snapshot.stockCode(), snapshot.seq());
                relay.onSnapshot(snapshot);
            }
            case "update" -> {
                OrderBookUpdate update = objectMapper.readValue(data, OrderBookUpdate.class);
                long expected = lastSeqs.getOrDefault(update.stockCode(), 0L) + 1;
                if (update.seq() != expected) {
                    throw new IOException("호가 seq가 건너뛰었습니다: " + update.stockCode()
                            + " 기대 " + expected + ", 받음 " + update.seq());
                }
                lastSeqs.put(update.stockCode(), update.seq());
                relay.onUpdate(update);
            }
            default -> {
            }
        }
    }
}
