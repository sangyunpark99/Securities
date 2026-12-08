package com.sangyunpark99.exchangeserver.order;

import com.sangyunpark99.common.TradeEvent;
import com.sangyunpark99.exchangeserver.exception.ErrorCode;
import com.sangyunpark99.exchangeserver.exception.OrderException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.RejectedExecutionException;

@Service
@RequiredArgsConstructor
public class OrderAcceptService {

    private final ReceivedOrderService receivedOrderService;
    private final OrderRouter orderRouter;

    public CompletableFuture<List<TradeEvent>> accept(OrderCommand command) {
        if (!receivedOrderService.register(command.orderId())) {
            throw new OrderException(ErrorCode.DUPLICATE_ORDER_ID);
        }

        CompletableFuture<List<TradeEvent>> result = orderRouter.route(command);
        if (result.isCompletedExceptionally() && result.exceptionNow() instanceof RejectedExecutionException) {
            receivedOrderService.close(command.orderId());
        }
        return result;
    }
}
