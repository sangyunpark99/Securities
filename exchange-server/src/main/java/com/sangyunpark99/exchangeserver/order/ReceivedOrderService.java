package com.sangyunpark99.exchangeserver.order;

import com.sangyunpark99.exchangeserver.exception.ErrorCode;
import com.sangyunpark99.exchangeserver.exception.OrderException;
import com.sangyunpark99.exchangeserver.order.repository.ReceivedOrderRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class ReceivedOrderService {

    private final ReceivedOrderRepository receivedOrderRepository;

    public boolean register(long orderId) {
        try {
            return save(ReceivedOrder.received(orderId));
        } catch (DataAccessException e) {
            throw new OrderException(ErrorCode.ORDER_STORAGE_FAILED);
        }
    }

    public OrderReceiptStatus inquire(long orderId) {
        try {
            if (save(ReceivedOrder.closed(orderId))) {
                return OrderReceiptStatus.UNKNOWN;
            }
            boolean closed = receivedOrderRepository.findByOrderId(orderId)
                    .map(ReceivedOrder::isClosed)
                    .orElse(true);
            return closed ? OrderReceiptStatus.UNKNOWN : OrderReceiptStatus.RECEIVED;
        } catch (DataAccessException e) {
            throw new OrderException(ErrorCode.ORDER_STORAGE_FAILED);
        }
    }

    private boolean save(ReceivedOrder receivedOrder) {
        try {
            receivedOrderRepository.saveAndFlush(receivedOrder);
            return true;
        } catch (DataIntegrityViolationException e) {
            return false;
        }
    }
}
