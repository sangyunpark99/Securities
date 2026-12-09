package com.sangyunpark99.securitiesserver.orderbook.controller;

import com.sangyunpark99.common.OrderBookSnapshot;
import com.sangyunpark99.common.OrderBookUpdate;
import com.sangyunpark99.common.OrderSide;
import com.sangyunpark99.common.PriceLevel;
import com.sangyunpark99.securitiesserver.auth.JwtProvider;
import com.sangyunpark99.securitiesserver.orderbook.OrderBookRelay;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(OrderBookController.class)
@Import({JwtProvider.class, OrderBookRelay.class})
class OrderBookControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtProvider jwtProvider;

    @Autowired
    private OrderBookRelay orderBookRelay;

    @Test
    @DisplayName("구독하면 보관 중인 호가 스냅샷을 먼저 받고, 이후 증분과 초기화를 받는다")
    void subscribe_snapshotThenUpdateAndReset() throws Exception {
        orderBookRelay.onSnapshot(new OrderBookSnapshot("005930", 1L,
                List.of(new PriceLevel(OrderSide.BUY, 10_000L, 10L)), List.of()));

        MvcResult result = mockMvc.perform(get("/orderbook/stream")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtProvider.issue(7L)))
                .andExpect(request().asyncStarted())
                .andReturn();
        awaitBody(result, "event:snapshot");

        orderBookRelay.onUpdate(new OrderBookUpdate("005930", 2L,
                List.of(new PriceLevel(OrderSide.SELL, 10_100L, 5L))));
        orderBookRelay.reset();
        String body = awaitBody(result, "event:reset");

        assertThat(body.indexOf("event:snapshot")).isLessThan(body.indexOf("event:update"));
        assertThat(body.indexOf("event:update")).isLessThan(body.indexOf("event:reset"));
        assertThat(body).contains("\"price\":10000").contains("\"price\":10100");
    }

    @Test
    @DisplayName("토큰이 없으면 구독하지 않고 401과 UNAUTHORIZED로 응답한다")
    void noToken_unauthorized() throws Exception {
        mockMvc.perform(get("/orderbook/stream"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    private static String awaitBody(MvcResult result, String expected) throws Exception {
        long deadline = System.nanoTime() + Duration.ofSeconds(1).toNanos();
        String body = result.getResponse().getContentAsString();
        while (!body.contains(expected) && System.nanoTime() < deadline) {
            Thread.sleep(10);
            body = result.getResponse().getContentAsString();
        }
        return body;
    }
}
