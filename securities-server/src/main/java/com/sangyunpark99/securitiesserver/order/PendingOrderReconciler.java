package com.sangyunpark99.securitiesserver.order;

import com.sangyunpark99.securitiesserver.order.exchange.ExchangeCallFailedException;
import com.sangyunpark99.securitiesserver.order.exchange.ExchangeClient;
import com.sangyunpark99.securitiesserver.order.exchange.ExchangeReceiptStatus;
import com.sangyunpark99.securitiesserver.order.repository.OrderRepository;
import io.micrometer.core.instrument.MeterRegistry;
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

    private static final Duration PENDING_THRESHOLD = Duration.ofSeconds(10);

    private final OrderRepository orderRepository;
    private final ExchangeClient exchangeClient;
    private final OrderService orderService;
    private final MeterRegistry meterRegistry;

    @Scheduled(initialDelay = 10, fixedDelay = 10, timeUnit = TimeUnit.SECONDS)
    public void reconcile() {
        reconcile(LocalDateTime.now());
    }

    void reconcile(LocalDateTime now) {
        List<Order> pendingOrders = orderRepository.findTop100ByStatusAndExchangeReceivedAtIsNullAndCreatedAtBeforeOrderByIdAsc(
                OrderStatus.PENDING_NEW, now.minus(PENDING_THRESHOLD));

        for (Order order : pendingOrders) {
            try {
                ExchangeReceiptStatus status = exchangeClient.inquire(order.getId());
                if (status == ExchangeReceiptStatus.UNKNOWN) {
                    orderService.rejectPendingOrder(order.getId());
                    count("rejected");
                    log.info("거래소가 받지 않은 주문을 거부했습니다. orderId={}", order.getId());
                } else {
                    orderService.markExchangeReceived(order.getId());
                    count("exchange_received");
                    log.warn("거래소가 받은 주문의 체결 결과를 알 수 없어 PENDING_NEW로 둡니다. orderId={}", order.getId());
                }
            } catch (ExchangeCallFailedException e) {
                count("inquiry_failed");
                log.warn("거래소 조회에 실패해 다음에 다시 확인합니다. orderId={}", order.getId(), e);
            } catch (RuntimeException e) {
                count("error");
                log.error("주문 정리에 실패했습니다. orderId={}", order.getId(), e);
            }
        }
    }

    private void count(String outcome) {
        meterRegistry.counter("orders.reconcile", "outcome", outcome).increment();
    }
}
