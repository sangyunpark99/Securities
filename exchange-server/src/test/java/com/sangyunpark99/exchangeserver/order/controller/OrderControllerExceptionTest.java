package com.sangyunpark99.exchangeserver.order.controller;

import com.sangyunpark99.exchangeserver.exception.ErrorCode;
import com.sangyunpark99.exchangeserver.exception.OrderException;
import com.sangyunpark99.exchangeserver.order.OrderRouter;
import com.sangyunpark99.exchangeserver.order.ReceivedOrderService;
import org.junit.jupiter.api.BeforeEach;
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
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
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

    @MockitoBean
    private ReceivedOrderService receivedOrderService;

    @BeforeEach
    void setUp() {
        given(receivedOrderService.register(anyLong())).willReturn(true);
    }

    @Test
    @DisplayName("워커 큐에서 주문이 거부되면 429로 응답한다")
    void rejected_tooManyRequests() throws Exception {
        given(orderRouter.route(any())).willReturn(CompletableFuture.failedFuture(new RejectedExecutionException()));

        mockMvc.perform(asyncDispatch(startOrder()))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.status").value(429))
                .andExpect(jsonPath("$.code").value("ORDER_REJECTED"));
    }

    @Test
    @DisplayName("워커 큐에서 주문이 거부되면 그 주문 번호를 닫는다")
    void rejected_receiptClosed() throws Exception {
        given(orderRouter.route(any())).willReturn(CompletableFuture.failedFuture(new RejectedExecutionException()));

        mockMvc.perform(asyncDispatch(startOrder()));

        verify(receivedOrderService).close(1L);
    }

    @Test
    @DisplayName("매칭 중 예외가 나면 체결이 일어났을 수 있으므로 주문 번호를 닫지 않는다")
    void matchingFailed_receiptKept() throws Exception {
        given(orderRouter.route(any())).willReturn(CompletableFuture.failedFuture(new IllegalArgumentException()));

        mockMvc.perform(asyncDispatch(startOrder()));

        verify(receivedOrderService, never()).close(anyLong());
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
                .andExpect(jsonPath("$.status").value(500))
                .andExpect(jsonPath("$.code").value("MATCHING_FAILED"));
    }

    @Test
    @DisplayName("매칭 예외가 CompletionException으로 감싸져 와도 500으로 응답한다")
    void wrappedMatchingFailed_internalServerError() throws Exception {
        given(orderRouter.route(any())).willReturn(CompletableFuture.failedFuture(new CompletionException(new IllegalStateException())));

        mockMvc.perform(asyncDispatch(startOrder()))
                .andExpect(status().isInternalServerError());
    }

    @Test
    @DisplayName("OrderException이 오면 ErrorCode의 상태 코드와 code로 응답한다")
    void orderException_respondsWithErrorCode() throws Exception {
        given(orderRouter.route(any())).willReturn(CompletableFuture.failedFuture(new OrderException(ErrorCode.ORDER_NOT_FOUND)));

        mockMvc.perform(asyncDispatch(startOrder()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.code").value("ORDER_NOT_FOUND"));
    }

    @Test
    @DisplayName("OrderException이 CompletionException으로 감싸져 와도 ErrorCode의 상태 코드로 응답한다")
    void wrappedOrderException_respondsWithErrorCode() throws Exception {
        given(orderRouter.route(any())).willReturn(CompletableFuture.failedFuture(new CompletionException(new OrderException(ErrorCode.ORDER_NOT_FOUND))));

        mockMvc.perform(asyncDispatch(startOrder()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ORDER_NOT_FOUND"));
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
