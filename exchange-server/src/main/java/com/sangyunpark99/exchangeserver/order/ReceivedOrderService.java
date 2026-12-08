package com.sangyunpark99.exchangeserver.order;

import com.sangyunpark99.exchangeserver.exception.ErrorCode;
import com.sangyunpark99.exchangeserver.exception.OrderException;
import com.sangyunpark99.exchangeserver.order.repository.ReceivedOrderRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

@Slf4j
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

    public void close(long orderId) {
        try {
            receivedOrderRepository.findByOrderId(orderId).ifPresent(receivedOrder -> {
                receivedOrder.close();
                receivedOrderRepository.saveAndFlush(receivedOrder);
            });
        } catch (DataAccessException e) {
            log.warn("거부된 주문 번호를 닫지 못했습니다. orderId={}", orderId, e);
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
