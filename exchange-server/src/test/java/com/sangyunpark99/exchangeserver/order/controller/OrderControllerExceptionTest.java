package com.sangyunpark99.exchangeserver.order.controller;

import com.sangyunpark99.exchangeserver.order.OrderRouter;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.RejectedExecutionException;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(OrderController.class)
class OrderControllerExceptionTest {

    private static final String ORDER_JSON = """
            {"orderId":1,"stockCode":"005930","orderSide":"BUY","orderType":"LIMIT","price":70000,"quantity":10}
            """;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private OrderRouter orderRouter;

    @Test
    @DisplayName("워커 큐에서 주문이 거부되면 429로 응답한다")
    void rejected_tooManyRequests() throws Exception {
        given(orderRouter.route(any())).willReturn(CompletableFuture.failedFuture(new RejectedExecutionException()));

        mockMvc.perform(asyncDispatch(startOrder()))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.status").value(429));
    }

    @Test
    @DisplayName("거부 예외가 CompletionException으로 감싸져 와도 429로 응답한다")
    void wrappedRejected_tooManyRequests() throws Exception {
        given(orderRouter.route(any())).willReturn(CompletableFuture.failedFuture(new CompletionException(new RejectedExecutionException())));

        mockMvc.perform(asyncDispatch(startOrder()))
                .andExpect(status().isTooManyRequests());
    }

    @Test
    @DisplayName("매칭 중 예외가 나면 500으로 응답한다")
    void matchingFailed_internalServerError() throws Exception {
        given(orderRouter.route(any())).willReturn(CompletableFuture.failedFuture(new IllegalArgumentException()));

        mockMvc.perform(asyncDispatch(startOrder()))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.status").value(500));
    }

    @Test
    @DisplayName("매칭 예외가 CompletionException으로 감싸져 와도 500으로 응답한다")
    void wrappedMatchingFailed_internalServerError() throws Exception {
        given(orderRouter.route(any())).willReturn(CompletableFuture.failedFuture(new CompletionException(new IllegalStateException())));

        mockMvc.perform(asyncDispatch(startOrder()))
                .andExpect(status().isInternalServerError());
    }

    @Test
    @DisplayName("요청 검증 실패는 예외 핸들러를 추가해도 그대로 400으로 응답한다")
    void invalidRequest_stillBadRequest() throws Exception {
        mockMvc.perform(post("/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderId\":1,\"stockCode\":\"005930\",\"orderSide\":\"BUY\",\"orderType\":\"LIMIT\",\"price\":70000,\"quantity\":0}"))
                .andExpect(request().asyncNotStarted())
                .andExpect(status().isBadRequest());
    }

    private MvcResult startOrder() throws Exception {
        return mockMvc.perform(post("/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ORDER_JSON))
                .andExpect(request().asyncStarted())
                .andReturn();
    }
}
