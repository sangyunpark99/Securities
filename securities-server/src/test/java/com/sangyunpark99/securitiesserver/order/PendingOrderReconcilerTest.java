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
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.client.ResourceAccessException;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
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

        reconciler.reconcile(LocalDateTime.now().plusMinutes(2));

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

        reconciler.reconcile(LocalDateTime.now().plusMinutes(2));

        assertThat(order(orderId).getStatus()).isEqualTo(OrderStatus.REJECTED);
        assertThat(holdingRepository.findByAccountIdAndStockCode(account.getId(), STOCK_CODE).orElseThrow()
                .getReservedQuantity()).isZero();
    }

    @Test
    @DisplayName("거래소가 받은 주문은 PENDING_NEW와 묶인 금액을 그대로 둔다")
    void received_pendingKept() {
        Long orderId = pendingOrder(OrderSide.BUY, 10L);
        given(exchangeClient.inquire(orderId)).willReturn(ExchangeReceiptStatus.RECEIVED);

        reconciler.reconcile(LocalDateTime.now().plusMinutes(2));

        assertThat(order(orderId).getStatus()).isEqualTo(OrderStatus.PENDING_NEW);
        assertThat(account().getReserved()).isEqualTo(700_000L);
    }

    @Test
    @DisplayName("거래소 조회에 실패하면 PENDING_NEW로 두고 다음 실행에 다시 확인한다")
    void inquiryFailed_pendingKept() {
        Long orderId = pendingOrder(OrderSide.BUY, 10L);
        given(exchangeClient.inquire(orderId)).willThrow(new ExchangeCallFailedException(new ResourceAccessException("timeout")));

        reconciler.reconcile(LocalDateTime.now().plusMinutes(2));

        assertThat(order(orderId).getStatus()).isEqualTo(OrderStatus.PENDING_NEW);
        assertThat(account().getReserved()).isEqualTo(700_000L);
    }

    @Test
    @DisplayName("만들어진 지 1분이 지나지 않은 주문은 조회하지 않는다")
    void recentOrder_notInquired() {
        Long orderId = pendingOrder(OrderSide.BUY, 10L);

        reconciler.reconcile(LocalDateTime.now());

        verify(exchangeClient, never()).inquire(anyLong());
        assertThat(order(orderId).getStatus()).isEqualTo(OrderStatus.PENDING_NEW);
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
