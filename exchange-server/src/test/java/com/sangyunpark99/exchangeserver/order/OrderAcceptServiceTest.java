package com.sangyunpark99.exchangeserver.order;

import com.sangyunpark99.common.OrderSide;
import com.sangyunpark99.common.OrderType;
import com.sangyunpark99.common.TradeEvent;
import com.sangyunpark99.exchangeserver.exception.ErrorCode;
import com.sangyunpark99.exchangeserver.exception.OrderException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.RejectedExecutionException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class OrderAcceptServiceTest {

    private static final long ORDER_ID = 1L;

    private final ReceivedOrderService receivedOrderService = mock(ReceivedOrderService.class);
    private final OrderRouter orderRouter = mock(OrderRouter.class);
    private final OrderAcceptService orderAcceptService = new OrderAcceptService(receivedOrderService, orderRouter);

    @Test
    @DisplayName("이미 받은 주문 번호면 DUPLICATE_ORDER_ID 예외가 나고 매칭으로 보내지 않는다")
    void duplicateOrderId_rejected() {
        given(receivedOrderService.register(ORDER_ID)).willReturn(false);

        assertThatThrownBy(() -> orderAcceptService.accept(command()))
                .isInstanceOfSatisfying(OrderException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.DUPLICATE_ORDER_ID));
        verify(orderRouter, never()).route(any());
    }

    @Test
    @DisplayName("매칭으로 넘어가면 주문 번호를 닫지 않는다")
    void routed_receiptKept() {
        given(receivedOrderService.register(ORDER_ID)).willReturn(true);
        CompletableFuture<List<TradeEvent>> routed = new CompletableFuture<>();
        given(orderRouter.route(any())).willReturn(routed);

        assertThat(orderAcceptService.accept(command())).isSameAs(routed);
        verify(receivedOrderService, never()).close(anyLong());
    }

    @Test
    @DisplayName("워커 큐에서 거부되면 주문 번호를 닫는다")
    void queueRejected_receiptClosed() {
        given(receivedOrderService.register(ORDER_ID)).willReturn(true);
        given(orderRouter.route(any())).willReturn(CompletableFuture.failedFuture(new RejectedExecutionException()));

        orderAcceptService.accept(command());

        verify(receivedOrderService).close(ORDER_ID);
    }

    @Test
    @DisplayName("매칭 도중 예외가 나면 체결이 일어났을 수 있으므로 주문 번호를 닫지 않는다")
    void matchingFailed_receiptKept() {
        given(receivedOrderService.register(ORDER_ID)).willReturn(true);
        given(orderRouter.route(any())).willReturn(CompletableFuture.failedFuture(new IllegalStateException()));

        orderAcceptService.accept(command());

        verify(receivedOrderService, never()).close(anyLong());
    }

    private static OrderCommand command() {
        return new OrderCommand(ORDER_ID, "005930", OrderSide.BUY, OrderType.LIMIT, 70_000L, 10L, 10L, System.currentTimeMillis());
    }
}
