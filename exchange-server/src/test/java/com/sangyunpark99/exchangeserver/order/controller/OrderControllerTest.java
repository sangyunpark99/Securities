package com.sangyunpark99.exchangeserver.order.controller;

import com.sangyunpark99.exchangeserver.config.MatchingConfig;
import com.sangyunpark99.exchangeserver.order.OrderAcceptService;
import com.sangyunpark99.exchangeserver.order.OrderReceiptStatus;
import com.sangyunpark99.exchangeserver.order.ResponseDelay;
import com.sangyunpark99.exchangeserver.order.ReceivedOrderService;
import com.sangyunpark99.exchangeserver.orderbook.OrderBookPublisher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

import java.util.concurrent.atomic.AtomicLong;

import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(OrderController.class)
@Import({MatchingConfig.class, OrderBookPublisher.class, OrderAcceptService.class, ResponseDelay.class})
class OrderControllerTest {

    private static final AtomicLong ORDER_IDS = new AtomicLong();

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ReceivedOrderService receivedOrderService;

    @BeforeEach
    void setUp() {
        given(receivedOrderService.register(anyLong())).willReturn(true);
    }

    @Test
    @DisplayName("반대편 주문이 없으면 비동기로 처리된 뒤 빈 배열로 응답한다")
    void noOppositeOrder_respondsEmptyArray() throws Exception {
        MvcResult result = mockMvc.perform(post("/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderJson(nextOrderId(), "TEST01", "BUY", "LIMIT", 70_000L, 10L)))
                .andExpect(request().asyncStarted())
                .andExpect(request().asyncResult(hasSize(0)))
                .andReturn();

        mockMvc.perform(asyncDispatch(result))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));
    }

    @Test
    @DisplayName("반대편 주문과 체결되면 체결 결과를 JSON으로 응답한다")
    void matched_respondsTradeEvents() throws Exception {
        long buyOrderId = nextOrderId();
        long sellOrderId = nextOrderId();
        order(orderJson(buyOrderId, "TEST02", "BUY", "LIMIT", 70_000L, 10L));

        order(orderJson(sellOrderId, "TEST02", "SELL", "LIMIT", 70_000L, 10L))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].buyOrderId").value(buyOrderId))
                .andExpect(jsonPath("$[0].sellOrderId").value(sellOrderId))
                .andExpect(jsonPath("$[0].stockCode").value("TEST02"))
                .andExpect(jsonPath("$[0].price").value(70_000))
                .andExpect(jsonPath("$[0].quantity").value(10));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"stockCode\":\"TEST03\",\"orderSide\":\"BUY\",\"orderType\":\"LIMIT\",\"price\":70000,\"quantity\":10}",
            "{\"orderId\":0,\"stockCode\":\"TEST03\",\"orderSide\":\"BUY\",\"orderType\":\"LIMIT\",\"price\":70000,\"quantity\":10}",
            "{\"orderId\":1,\"orderSide\":\"BUY\",\"orderType\":\"LIMIT\",\"price\":70000,\"quantity\":10}",
            "{\"orderId\":1,\"stockCode\":\" \",\"orderSide\":\"BUY\",\"orderType\":\"LIMIT\",\"price\":70000,\"quantity\":10}",
            "{\"orderId\":1,\"stockCode\":\"TEST03\",\"orderType\":\"LIMIT\",\"price\":70000,\"quantity\":10}",
            "{\"orderId\":1,\"stockCode\":\"TEST03\",\"orderSide\":\"BUY\",\"price\":70000,\"quantity\":10}",
            "{\"orderId\":1,\"stockCode\":\"TEST03\",\"orderSide\":\"BUY\",\"orderType\":\"LIMIT\",\"quantity\":10}",
            "{\"orderId\":1,\"stockCode\":\"TEST03\",\"orderSide\":\"BUY\",\"orderType\":\"LIMIT\",\"price\":-1,\"quantity\":10}",
            "{\"orderId\":1,\"stockCode\":\"TEST03\",\"orderSide\":\"BUY\",\"orderType\":\"LIMIT\",\"price\":70000}",
            "{\"orderId\":1,\"stockCode\":\"TEST03\",\"orderSide\":\"BUY\",\"orderType\":\"LIMIT\",\"price\":70000,\"quantity\":0}"
    })
    @DisplayName("검증에 실패하면 비동기 처리를 시작하지 않고 400으로 응답한다")
    void invalidRequest_badRequest(String body) throws Exception {
        mockMvc.perform(post("/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(request().asyncNotStarted())
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("orderSide에 없는 값을 보내면 400으로 응답한다")
    void unknownOrderSide_badRequest() throws Exception {
        mockMvc.perform(post("/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderJson(nextOrderId(), "TEST04", "BUYY", "LIMIT", 70_000L, 10L)))
                .andExpect(request().asyncNotStarted())
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("호가창에 남은 주문을 취소하면 204로 응답하고 이후 체결되지 않는다")
    void cancelRestingOrder_noContent() throws Exception {
        long buyOrderId = nextOrderId();
        order(orderJson(buyOrderId, "TEST05", "BUY", "LIMIT", 70_000L, 10L));

        cancel(cancelJson(buyOrderId, "TEST05"))
                .andExpect(status().isNoContent());

        order(orderJson(nextOrderId(), "TEST05", "SELL", "LIMIT", 70_000L, 10L))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));
    }

    @Test
    @DisplayName("없는 주문을 취소하면 404와 ORDER_NOT_FOUND로 응답한다")
    void cancelUnknownOrder_notFound() throws Exception {
        cancel(cancelJson(nextOrderId(), "TEST06"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ORDER_NOT_FOUND"));
    }

    @Test
    @DisplayName("같은 주문을 두 번 취소하면 두 번째는 404로 응답한다")
    void cancelTwice_secondNotFound() throws Exception {
        long orderId = nextOrderId();
        order(orderJson(orderId, "TEST07", "BUY", "LIMIT", 70_000L, 10L));
        cancel(cancelJson(orderId, "TEST07")).andExpect(status().isNoContent());

        cancel(cancelJson(orderId, "TEST07"))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("같은 주문 번호로 다시 주문하면 409와 DUPLICATE_ORDER_ID로 응답한다")
    void duplicateOrderId_conflict() throws Exception {
        long orderId = nextOrderId();
        given(receivedOrderService.register(orderId)).willReturn(false);

        mockMvc.perform(post("/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderJson(orderId, "TEST09", "BUY", "LIMIT", 70_000L, 10L)))
                .andExpect(request().asyncNotStarted())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_ORDER_ID"));
    }

    @Test
    @DisplayName("받은 주문을 조회하면 RECEIVED로 응답한다")
    void inquireReceivedOrder_received() throws Exception {
        long orderId = nextOrderId();
        given(receivedOrderService.inquire(orderId)).willReturn(OrderReceiptStatus.RECEIVED);

        inquire(orderId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orderId").value(orderId))
                .andExpect(jsonPath("$.status").value("RECEIVED"));
    }

    @Test
    @DisplayName("받지 않은 주문을 조회하면 UNKNOWN으로 응답한다")
    void inquireUnknownOrder_unknown() throws Exception {
        long orderId = nextOrderId();
        given(receivedOrderService.inquire(orderId)).willReturn(OrderReceiptStatus.UNKNOWN);

        inquire(orderId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UNKNOWN"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"stockCode\":\"TEST08\"}",
            "{\"orderId\":0,\"stockCode\":\"TEST08\"}",
            "{\"orderId\":1}",
            "{\"orderId\":1,\"stockCode\":\" \"}"
    })
    @DisplayName("취소 요청 검증에 실패하면 비동기 처리를 시작하지 않고 400으로 응답한다")
    void invalidCancelRequest_badRequest(String body) throws Exception {
        mockMvc.perform(post("/orders/cancel")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(request().asyncNotStarted())
                .andExpect(status().isBadRequest());
    }

    private ResultActions inquire(long orderId) throws Exception {
        return mockMvc.perform(post("/orders/{orderId}/inquiry", orderId));
    }

    private static long nextOrderId() {
        return ORDER_IDS.incrementAndGet();
    }

    private ResultActions cancel(String body) throws Exception {
        MvcResult result = mockMvc.perform(post("/orders/cancel")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(request().asyncStarted())
                .andReturn();
        result.getAsyncResult();

        return mockMvc.perform(asyncDispatch(result));
    }

    private static String cancelJson(long orderId, String stockCode) {
        return """
                {"orderId":%d,"stockCode":"%s"}
                """.formatted(orderId, stockCode);
    }

    private ResultActions order(String body) throws Exception {
        MvcResult result = mockMvc.perform(post("/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(request().asyncStarted())
                .andReturn();
        result.getAsyncResult();

        return mockMvc.perform(asyncDispatch(result));
    }

    private static String orderJson(long orderId, String stockCode, String orderSide, String orderType, long price, long quantity) {
        return """
                {"orderId":%d,"stockCode":"%s","orderSide":"%s","orderType":"%s","price":%d,"quantity":%d}
                """.formatted(orderId, stockCode, orderSide, orderType, price, quantity);
    }
}
