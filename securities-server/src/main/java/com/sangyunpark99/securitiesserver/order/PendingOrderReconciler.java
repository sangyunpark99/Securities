package com.sangyunpark99.securitiesserver.order;

import com.sangyunpark99.securitiesserver.order.exchange.ExchangeCallFailedException;
import com.sangyunpark99.securitiesserver.order.exchange.ExchangeClient;
import com.sangyunpark99.securitiesserver.order.exchange.ExchangeReceiptStatus;
import com.sangyunpark99.securitiesserver.order.repository.OrderRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.TimeUnit;

@Slf4j
@Component
@RequiredArgsConstructor
public class PendingOrderReconciler {

    private static final Duration PENDING_THRESHOLD = Duration.ofMinutes(1);

    private final OrderRepository orderRepository;
    private final ExchangeClient exchangeClient;
    private final OrderService orderService;

    @Scheduled(initialDelay = 1, fixedDelay = 1, timeUnit = TimeUnit.MINUTES)
    public void reconcile() {
        reconcile(LocalDateTime.now());
    }

    void reconcile(LocalDateTime now) {
        List<Order> pendingOrders = orderRepository.findTop100ByStatusAndCreatedAtBeforeOrderByIdAsc(
                OrderStatus.PENDING_NEW, now.minus(PENDING_THRESHOLD));

        for (Order order : pendingOrders) {
            try {
                ExchangeReceiptStatus status = exchangeClient.inquire(order.getId());
                if (status == ExchangeReceiptStatus.UNKNOWN) {
                    orderService.rejectPendingOrder(order.getId());
                    log.info("거래소가 받지 않은 주문을 거부했습니다. orderId={}", order.getId());
                } else {
                    log.warn("거래소가 받은 주문이 PENDING_NEW로 남아 있습니다. orderId={}", order.getId());
                }
            } catch (ExchangeCallFailedException e) {
                log.warn("거래소 조회에 실패해 다음에 다시 확인합니다. orderId={}", order.getId(), e);
            }
        }
    }
}
