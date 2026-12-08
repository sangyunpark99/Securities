package com.sangyunpark99.securitiesserver.order;

import com.sangyunpark99.common.OrderSide;
import com.sangyunpark99.securitiesserver.account.Account;
import com.sangyunpark99.securitiesserver.account.repository.AccountRepository;
import com.sangyunpark99.securitiesserver.exception.BusinessException;
import com.sangyunpark99.securitiesserver.holding.Holding;
import com.sangyunpark99.securitiesserver.holding.repository.HoldingRepository;
import com.sangyunpark99.securitiesserver.order.exchange.ExchangeCallFailedException;
import com.sangyunpark99.securitiesserver.order.exchange.ExchangeClient;
import com.sangyunpark99.securitiesserver.order.exchange.ExchangeReceiptStatus;
import com.sangyunpark99.securitiesserver.order.repository.OrderRepository;
import com.sangyunpark99.securitiesserver.order.repository.TradeHistoryRepository;
import com.sangyunpark99.securitiesserver.user.User;
import com.sangyunpark99.securitiesserver.user.UserRepository;
import io.micrometer.core.instrument.MeterRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.client.ResourceAccessException;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

@SpringBootTest
class PendingOrderReconcilerTest {

    private static final String STOCK_CODE = "005930";

    @Autowired
    private PendingOrderReconciler reconciler;

    @Autowired
    private OrderService orderService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private TradeHistoryRepository tradeHistoryRepository;

    @Autowired
    private HoldingRepository holdingRepository;

    @Autowired
    private MeterRegistry meterRegistry;

    @MockitoBean
    private ExchangeClient exchangeClient;

    private Account account;

    @BeforeEach
    void setUp() {
        User user = userRepository.save(User.create("buyer@example.com", "홍길동", "hashed-password"));
        Account opened = Account.open(user, "110-0000-0001");
        opened.deposit(1_000_000L);
        account = accountRepository.save(opened);
    }

    @AfterEach
    void tearDown() {
        tradeHistoryRepository.deleteAll();
        orderRepository.deleteAll();
        holdingRepository.deleteAll();
        accountRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    @DisplayName("거래소가 모르는 매수 주문은 REJECTED가 되고 묶인 금액이 풀린다")
    void unknownBuy_rejectedAndReleased() {
        Long orderId = pendingOrder(OrderSide.BUY, 10L);
        given(exchangeClient.inquire(orderId)).willReturn(ExchangeReceiptStatus.UNKNOWN);

        reconciler.reconcile(LocalDateTime.now().plusSeconds(20));

        assertThat(order(orderId).getStatus()).isEqualTo(OrderStatus.REJECTED);
        assertThat(account().getReserved()).isZero();
    }

    @Test
    @DisplayName("거래소가 모르는 매도 주문은 REJECTED가 되고 묶인 보유 주식이 풀린다")
    void unknownSell_rejectedAndReleased() {
        Holding holding = Holding.open(account, STOCK_CODE);
        holding.add(10L);
        holdingRepository.save(holding);
        Long orderId = pendingOrder(OrderSide.SELL, 4L);
        given(exchangeClient.inquire(orderId)).willReturn(ExchangeReceiptStatus.UNKNOWN);

        reconciler.reconcile(LocalDateTime.now().plusSeconds(20));

        assertThat(order(orderId).getStatus()).isEqualTo(OrderStatus.REJECTED);
        assertThat(holdingRepository.findByAccountIdAndStockCode(account.getId(), STOCK_CODE).orElseThrow()
                .getReservedQuantity()).isZero();
    }

    @Test
    @DisplayName("거래소가 받은 주문은 PENDING_NEW와 묶인 금액을 그대로 두고 수신 시각을 기록한다")
    void received_pendingKeptAndMarked() {
        Long orderId = pendingOrder(OrderSide.BUY, 10L);
        given(exchangeClient.inquire(orderId)).willReturn(ExchangeReceiptStatus.RECEIVED);

        reconciler.reconcile(LocalDateTime.now().plusSeconds(20));

        Order order = order(orderId);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.PENDING_NEW);
        assertThat(order.getExchangeReceivedAt()).isNotNull();
        assertThat(account().getReserved()).isEqualTo(700_000L);
    }

    @Test
    @DisplayName("수신 시각이 기록된 주문은 다음 실행부터 거래소에 다시 묻지 않는다")
    void markedOrder_notInquiredAgain() {
        Long orderId = pendingOrder(OrderSide.BUY, 10L);
        given(exchangeClient.inquire(orderId)).willReturn(ExchangeReceiptStatus.RECEIVED);

        reconciler.reconcile(LocalDateTime.now().plusSeconds(20));
        reconciler.reconcile(LocalDateTime.now().plusSeconds(40));

        verify(exchangeClient, times(1)).inquire(orderId);
    }

    @Test
    @DisplayName("거래소 조회에 실패하면 PENDING_NEW로 두고 다음 실행에 다시 확인한다")
    void inquiryFailed_pendingKept() {
        Long orderId = pendingOrder(OrderSide.BUY, 10L);
        given(exchangeClient.inquire(orderId)).willThrow(new ExchangeCallFailedException(new ResourceAccessException("timeout")));

        reconciler.reconcile(LocalDateTime.now().plusSeconds(20));

        assertThat(order(orderId).getStatus()).isEqualTo(OrderStatus.PENDING_NEW);
        assertThat(account().getReserved()).isEqualTo(700_000L);
    }

    @Test
    @DisplayName("만들어진 지 10초가 지나지 않은 주문은 조회하지 않는다")
    void recentOrder_notInquired() {
        Long orderId = pendingOrder(OrderSide.BUY, 10L);

        reconciler.reconcile(LocalDateTime.now());

        verify(exchangeClient, never()).inquire(anyLong());
        assertThat(order(orderId).getStatus()).isEqualTo(OrderStatus.PENDING_NEW);
    }

    @Test
    @DisplayName("한 주문을 정리하다 예외가 나도 다음 주문은 계속 정리한다")
    void failedOrder_nextOrderStillReconciled() {
        given(exchangeClient.placeOrder(any())).willThrow(new ExchangeCallFailedException(new ResourceAccessException("timeout")));
        placeIgnoringFailure();
        placeIgnoringFailure();
        List<Long> orderIds = orderRepository.findAll().stream().map(Order::getId).sorted().toList();
        Long failingOrderId = orderIds.get(0);
        Long nextOrderId = orderIds.get(1);
        given(exchangeClient.inquire(failingOrderId)).willThrow(new IllegalStateException("unexpected"));
        given(exchangeClient.inquire(nextOrderId)).willReturn(ExchangeReceiptStatus.UNKNOWN);

        reconciler.reconcile(LocalDateTime.now().plusSeconds(20));

        assertThat(order(failingOrderId).getStatus()).isEqualTo(OrderStatus.PENDING_NEW);
        assertThat(order(nextOrderId).getStatus()).isEqualTo(OrderStatus.REJECTED);
    }

    @Test
    @DisplayName("정리 결과마다 결과별 카운터가 올라간다")
    void reconcileOutcomesCounted() {
        given(exchangeClient.placeOrder(any())).willThrow(new ExchangeCallFailedException(new ResourceAccessException("timeout")));
        placeIgnoringFailure();
        placeIgnoringFailure();
        placeIgnoringFailure();
        placeIgnoringFailure();
        List<Long> orderIds = orderRepository.findAll().stream().map(Order::getId).sorted().toList();
        given(exchangeClient.inquire(orderIds.get(0))).willReturn(ExchangeReceiptStatus.UNKNOWN);
        given(exchangeClient.inquire(orderIds.get(1))).willReturn(ExchangeReceiptStatus.RECEIVED);
        given(exchangeClient.inquire(orderIds.get(2))).willThrow(new ExchangeCallFailedException(new ResourceAccessException("timeout")));
        given(exchangeClient.inquire(orderIds.get(3))).willThrow(new IllegalStateException("unexpected"));
        double rejected = reconcileCount("rejected");
        double received = reconcileCount("exchange_received");
        double inquiryFailed = reconcileCount("inquiry_failed");
        double error = reconcileCount("error");

        reconciler.reconcile(LocalDateTime.now().plusSeconds(20));

        assertThat(reconcileCount("rejected") - rejected).isEqualTo(1.0);
        assertThat(reconcileCount("exchange_received") - received).isEqualTo(1.0);
        assertThat(reconcileCount("inquiry_failed") - inquiryFailed).isEqualTo(1.0);
        assertThat(reconcileCount("error") - error).isEqualTo(1.0);
    }

    private double reconcileCount(String outcome) {
        return meterRegistry.counter("orders.reconcile", "outcome", outcome).count();
    }

    private void placeIgnoringFailure() {
        assertThatThrownBy(() -> orderService.placeOrder(account.getUser().getId(), STOCK_CODE, OrderSide.BUY, 70_000L, 1L))
                .isInstanceOf(BusinessException.class);
    }

    private Long pendingOrder(OrderSide side, long quantity) {
        given(exchangeClient.placeOrder(any())).willThrow(new ExchangeCallFailedException(new ResourceAccessException("timeout")));
        assertThatThrownBy(() -> orderService.placeOrder(account.getUser().getId(), STOCK_CODE, side, 70_000L, quantity))
                .isInstanceOf(BusinessException.class);
        return orderRepository.findAll().getFirst().getId();
    }

    private Order order(Long orderId) {
        return orderRepository.findById(orderId).orElseThrow();
    }

    private Account account() {
        return accountRepository.findById(account.getId()).orElseThrow();
    }
}
