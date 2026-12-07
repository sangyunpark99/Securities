package com.sangyunpark99.securitiesserver.order.controller;

import com.sangyunpark99.common.OrderSide;
import com.sangyunpark99.common.OrderType;
import com.sangyunpark99.securitiesserver.exception.BusinessException;
import com.sangyunpark99.securitiesserver.exception.ErrorCode;
import com.sangyunpark99.securitiesserver.order.OrderService;
import com.sangyunpark99.securitiesserver.order.OrderService.OrderResult;
import com.sangyunpark99.securitiesserver.order.OrderStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(OrderController.class)
class OrderControllerTest {

    private static final String ORDER_JSON = """
            {"stockCode":"005930","orderSide":"BUY","orderType":"LIMIT","price":70000,"quantity":10}
            """;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private OrderService orderService;

    @Test
    @DisplayName("주문에 성공하면 201과 주문 번호, 상태, 체결/남은 수량으로 응답한다")
    void placeOrder_created() throws Exception {
        given(orderService.placeOrder(1L, "005930", OrderSide.BUY, OrderType.LIMIT, 70_000L, 10L))
                .willReturn(new OrderResult(100L, OrderStatus.PARTIALLY_FILLED, 4L, 6L));

        mockMvc.perform(post("/accounts/1/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ORDER_JSON))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.orderId").value(100))
                .andExpect(jsonPath("$.status").value("PARTIALLY_FILLED"))
                .andExpect(jsonPath("$.filledQuantity").value(4))
                .andExpect(jsonPath("$.remainingQuantity").value(6));
    }

    @Test
    @DisplayName("서비스가 BusinessException을 던지면 ErrorCode의 상태 코드와 code로 응답한다")
    void businessException_mapped() throws Exception {
        given(orderService.placeOrder(anyLong(), anyString(), any(), any(), anyLong(), anyLong()))
                .willThrow(new BusinessException(ErrorCode.INSUFFICIENT_BALANCE));

        mockMvc.perform(post("/accounts/1/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ORDER_JSON))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_BALANCE"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"orderSide\":\"BUY\",\"orderType\":\"LIMIT\",\"price\":70000,\"quantity\":10}",
            "{\"stockCode\":\"005930\",\"orderType\":\"LIMIT\",\"price\":70000,\"quantity\":10}",
            "{\"stockCode\":\"005930\",\"orderSide\":\"BUY\",\"price\":70000,\"quantity\":10}",
            "{\"stockCode\":\"005930\",\"orderSide\":\"BUY\",\"orderType\":\"LIMIT\",\"quantity\":10}",
            "{\"stockCode\":\"005930\",\"orderSide\":\"BUY\",\"orderType\":\"LIMIT\",\"price\":-1,\"quantity\":10}",
            "{\"stockCode\":\"005930\",\"orderSide\":\"BUY\",\"orderType\":\"LIMIT\",\"price\":70000,\"quantity\":0}"
    })
    @DisplayName("요청 검증에 실패하면 서비스를 호출하지 않고 400으로 응답한다")
    void invalidRequest_badRequest(String body) throws Exception {
        mockMvc.perform(post("/accounts/1/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest());

        verify(orderService, never()).placeOrder(anyLong(), anyString(), any(), any(), anyLong(), anyLong());
    }
}
