package com.sangyunpark99.exchangeserver.orderbook;

import com.sangyunpark99.common.OrderBookUpdate;
import com.sangyunpark99.common.OrderSide;
import com.sangyunpark99.common.PriceLevel;
import com.sangyunpark99.exchangeserver.orderbook.controller.OrderBookController;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;

@WebMvcTest(OrderBookController.class)
@Import(OrderBookPublisher.class)
class OrderBookControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private OrderBookPublisher orderBookPublisher;

    @Test
    @DisplayName("구독하면 현재 호가 스냅샷을 먼저 받고, 이후 증분을 받는다")
    void subscribe_snapshotThenUpdate() throws Exception {
        orderBookPublisher.publish(new OrderBookUpdate("005930", 1L,
                List.of(new PriceLevel(OrderSide.BUY, 10_000L, 10L))));

        MvcResult result = mockMvc.perform(get("/orderbook/stream"))
                .andExpect(request().asyncStarted())
                .andReturn();
        awaitBody(result, "event:snapshot");

        orderBookPublisher.publish(new OrderBookUpdate("005930", 2L,
                List.of(new PriceLevel(OrderSide.SELL, 10_100L, 5L))));
        String body = awaitBody(result, "event:update");

        assertThat(body.indexOf("event:snapshot")).isLessThan(body.indexOf("event:update"));
        assertThat(body).contains("\"seq\":1").contains("\"price\":10000")
                .contains("\"seq\":2").contains("\"price\":10100");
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
