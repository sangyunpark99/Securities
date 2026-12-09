package com.sangyunpark99.securitiesserver.order;

import com.sangyunpark99.common.OrderSide;
import com.sangyunpark99.common.TradeEvent;
import com.sangyunpark99.securitiesserver.account.Account;
import com.sangyunpark99.securitiesserver.account.repository.AccountRepository;
import com.sangyunpark99.securitiesserver.exception.BusinessException;
import com.sangyunpark99.securitiesserver.exception.ErrorCode;
import com.sangyunpark99.securitiesserver.holding.Holding;
import com.sangyunpark99.securitiesserver.holding.repository.HoldingRepository;
import com.sangyunpark99.securitiesserver.notification.NotificationEmitters;
import com.sangyunpark99.securitiesserver.notification.TradeNotification;
import com.sangyunpark99.securitiesserver.order.OrderService.OrderResult;
import com.sangyunpark99.securitiesserver.order.exchange.ExchangeCallFailedException;
import com.sangyunpark99.securitiesserver.order.exchange.ExchangeClient;
import com.sangyunpark99.securitiesserver.order.exchange.ExchangeOrderRequest;
import com.sangyunpark99.securitiesserver.order.exchange.ExchangeRejectedException;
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
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.ResourceAccessException;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@SpringBootTest
class OrderServiceTest {

    private static final String STOCK_CODE = "005930";
    private static final long OTHER_ORDER_ID = 999_999L;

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

    @MockitoBean
    private NotificationEmitters notificationEmitters;

    private Long userId;
    private Long accountId;

    @BeforeEach
    void setUp() {
        Account account = createAccount("buyer@example.com", "110-0000-0001", 1_000_000L);
        userId = account.getUser().getId();
        accountId = account.getId();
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
    @DisplayName("지정가 매수가 체결 없이 접수되면 NEW이고 가격 × 수량만큼 묶인다")
    void limitBuy_noTrade_new() {
        given(exchangeClient.placeOrder(any())).willReturn(List.of());

        OrderResult result = orderService.placeOrder(userId, STOCK_CODE, OrderSide.BUY, 70_000L, 10L);

        assertThat(result.status()).isEqualTo(OrderStatus.NEW);
        assertThat(result.remainingQuantity()).isEqualTo(10L);
        Account account = account();
        assertThat(account.getBalance()).isEqualTo(1_000_000L);
        assertThat(account.getReserved()).isEqualTo(700_000L);
        assertThat(account.getAvailable()).isEqualTo(300_000L);
    }

    @Test
    @DisplayName("지정가 매수가 더 싼 가격에 전량 체결되면 FILLED이고 실제 체결 금액만 빠지며 묶인 금액은 모두 풀린다")
    void limitBuy_fullyFilledCheaper_settled() {
        given(exchangeClient.placeOrder(any())).willAnswer(invocation -> {
            ExchangeOrderRequest request = invocation.getArgument(0);
            return List.of(new TradeEvent(request.orderId(), OTHER_ORDER_ID, STOCK_CODE, 69_000L, 10L, System.currentTimeMillis()));
        });

        OrderResult result = orderService.placeOrder(userId, STOCK_CODE, OrderSide.BUY, 70_000L, 10L);

        assertThat(result.status()).isEqualTo(OrderStatus.FILLED);
        assertThat(result.filledQuantity()).isEqualTo(10L);
        Account account = account();
        assertThat(account.getReserved()).isZero();
        assertThat(account.getBalance()).isEqualTo(1_000_000L - 690_000L);
        assertThat(tradeHistoryRepository.findByOrderId(result.orderId()))
                .extracting(TradeHistory::getPrice, TradeHistory::getQuantity)
                .containsExactly(org.assertj.core.groups.Tuple.tuple(69_000L, 10L));
    }

    @Test
    @DisplayName("지정가 매수가 일부만 체결되면 PARTIALLY_FILLED이고 남은 수량만큼만 묶여 있다")
    void limitBuy_partiallyFilled() {
        given(exchangeClient.placeOrder(any())).willAnswer(invocation -> {
            ExchangeOrderRequest request = invocation.getArgument(0);
            return List.of(new TradeEvent(request.orderId(), OTHER_ORDER_ID, STOCK_CODE, 70_000L, 4L, System.currentTimeMillis()));
        });

        OrderResult result = orderService.placeOrder(userId, STOCK_CODE, OrderSide.BUY, 70_000L, 10L);

        assertThat(result.status()).isEqualTo(OrderStatus.PARTIALLY_FILLED);
        assertThat(result.remainingQuantity()).isEqualTo(6L);
        Account account = account();
        assertThat(account.getReserved()).isEqualTo(420_000L);
        assertThat(account.getBalance()).isEqualTo(1_000_000L - 280_000L);
    }

    @Test
    @DisplayName("호가창에 남아 있던 주문이 다른 주문과 체결되면 그 주문도 체결과 정산이 반영된다")
    void restingOrder_filledByCounterparty() {
        given(exchangeClient.placeOrder(any())).willReturn(List.of());
        OrderResult resting = orderService.placeOrder(userId, STOCK_CODE, OrderSide.BUY, 70_000L, 10L);

        Account seller = createAccount("seller@example.com", "110-0000-0002", 0L);
        giveHoldings(seller, 10L);
        given(exchangeClient.placeOrder(any())).willAnswer(invocation -> {
            ExchangeOrderRequest request = invocation.getArgument(0);
            return List.of(new TradeEvent(resting.orderId(), request.orderId(), STOCK_CODE, 70_000L, 10L, System.currentTimeMillis()));
        });

        OrderResult taker = orderService.placeOrder(seller.getUser().getId(), STOCK_CODE, OrderSide.SELL, 70_000L, 10L);

        assertThat(taker.status()).isEqualTo(OrderStatus.FILLED);
        assertThat(orderRepository.findById(resting.orderId()).orElseThrow().getStatus()).isEqualTo(OrderStatus.FILLED);
        Account buyer = account();
        assertThat(buyer.getReserved()).isZero();
        assertThat(buyer.getBalance()).isEqualTo(1_000_000L - 700_000L);
        assertThat(accountRepository.findById(seller.getId()).orElseThrow().getBalance()).isEqualTo(700_000L);
        assertThat(holding(seller.getId()).getQuantity()).isZero();
        assertThat(holding(seller.getId()).getReservedQuantity()).isZero();
        assertThat(holding(accountId).getQuantity()).isEqualTo(10L);
    }

    @Test
    @DisplayName("체결이 커밋되면 매수자와 매도자 모두에게 체결 알림을 보낸다")
    void filled_notifiesBothSides() {
        given(exchangeClient.placeOrder(any())).willReturn(List.of());
        OrderResult resting = orderService.placeOrder(userId, STOCK_CODE, OrderSide.BUY, 70_000L, 10L);

        Account seller = createAccount("seller@example.com", "110-0000-0002", 0L);
        giveHoldings(seller, 10L);
        given(exchangeClient.placeOrder(any())).willAnswer(invocation -> {
            ExchangeOrderRequest request = invocation.getArgument(0);
            return List.of(new TradeEvent(resting.orderId(), request.orderId(), STOCK_CODE, 70_000L, 10L, System.currentTimeMillis()));
        });

        Long sellerUserId = seller.getUser().getId();
        OrderResult taker = orderService.placeOrder(sellerUserId, STOCK_CODE, OrderSide.SELL, 70_000L, 10L);

        verify(notificationEmitters).send(userId, "trade",
                new TradeNotification(userId, resting.orderId(), STOCK_CODE, OrderSide.BUY, 70_000L, 10L));
        verify(notificationEmitters).send(sellerUserId, "trade",
                new TradeNotification(sellerUserId, taker.orderId(), STOCK_CODE, OrderSide.SELL, 70_000L, 10L));
    }

    @Test
    @DisplayName("체결이 없으면 체결 알림을 보내지 않는다")
    void noTrade_noNotification() {
        given(exchangeClient.placeOrder(any())).willReturn(List.of());

        orderService.placeOrder(userId, STOCK_CODE, OrderSide.BUY, 70_000L, 10L);

        verify(notificationEmitters, never()).send(anyLong(), anyString(), any());
    }

    @Test
    @DisplayName("체결 정산이 롤백되면 체결 알림을 보내지 않는다")
    void settlementRolledBack_noNotification() {
        given(exchangeClient.placeOrder(any())).willAnswer(invocation -> {
            ExchangeOrderRequest request = invocation.getArgument(0);
            return List.of(
                    new TradeEvent(request.orderId(), OTHER_ORDER_ID, STOCK_CODE, 70_000L, 5L, System.currentTimeMillis()),
                    new TradeEvent(request.orderId(), OTHER_ORDER_ID, STOCK_CODE, 70_000L, 6L, System.currentTimeMillis()));
        });

        assertErrorCode(() -> orderService.placeOrder(userId, STOCK_CODE, OrderSide.BUY, 70_000L, 10L),
                ErrorCode.INVALID_FILL_QUANTITY);

        verify(notificationEmitters, never()).send(anyLong(), anyString(), any());
    }

    @Test
    @DisplayName("내 주문 조회는 내 주문만 최신 주문부터 돌려준다")
    void findMyOrders_onlyMine_latestFirst() {
        given(exchangeClient.placeOrder(any())).willReturn(List.of());
        OrderResult first = orderService.placeOrder(userId, STOCK_CODE, OrderSide.BUY, 70_000L, 1L);
        OrderResult second = orderService.placeOrder(userId, STOCK_CODE, OrderSide.BUY, 71_000L, 1L);
        Account other = createAccount("other@example.com", "110-0000-0003", 1_000_000L);
        orderService.placeOrder(other.getUser().getId(), STOCK_CODE, OrderSide.BUY, 70_000L, 1L);

        List<Order> orders = orderService.findMyOrders(userId);

        assertThat(orders).extracting(Order::getId).containsExactly(second.orderId(), first.orderId());
    }

    @Test
    @DisplayName("매수가 체결되면 처음 사는 종목도 보유 주식이 생기고 체결 수량만큼 늘어난다")
    void buyFilled_holdingsAdded() {
        given(exchangeClient.placeOrder(any())).willAnswer(invocation -> {
            ExchangeOrderRequest request = invocation.getArgument(0);
            return List.of(new TradeEvent(request.orderId(), OTHER_ORDER_ID, STOCK_CODE, 70_000L, 4L, System.currentTimeMillis()));
        });

        orderService.placeOrder(userId, STOCK_CODE, OrderSide.BUY, 70_000L, 10L);

        Holding holding = holding(accountId);
        assertThat(holding.getQuantity()).isEqualTo(4L);
        assertThat(holding.getReservedQuantity()).isZero();
    }

    @Test
    @DisplayName("매도 주문을 접수하면 주문 수량만큼 보유 주식이 묶인다")
    void sellAccepted_holdingsReserved() {
        giveHoldings(account(), 10L);
        given(exchangeClient.placeOrder(any())).willReturn(List.of());

        OrderResult result = orderService.placeOrder(userId, STOCK_CODE, OrderSide.SELL, 70_000L, 4L);

        assertThat(result.status()).isEqualTo(OrderStatus.NEW);
        Holding holding = holding(accountId);
        assertThat(holding.getReservedQuantity()).isEqualTo(4L);
        assertThat(holding.getAvailableQuantity()).isEqualTo(6L);
    }

    @Test
    @DisplayName("보유 주식이 없으면 INSUFFICIENT_HOLDINGS로 거부되고 주문 저장도 거래소 호출도 없다")
    void sellWithoutHoldings_rejected() {
        assertErrorCode(() -> orderService.placeOrder(userId, STOCK_CODE, OrderSide.SELL, 70_000L, 1L),
                ErrorCode.INSUFFICIENT_HOLDINGS);

        assertThat(orderRepository.count()).isZero();
        verify(exchangeClient, never()).placeOrder(any());
    }

    @Test
    @DisplayName("매도 가능 수량보다 많이 팔면 INSUFFICIENT_HOLDINGS로 거부되고 묶인 수량은 그대로다")
    void sellMoreThanAvailable_rejected() {
        giveHoldings(account(), 5L);

        assertErrorCode(() -> orderService.placeOrder(userId, STOCK_CODE, OrderSide.SELL, 70_000L, 6L),
                ErrorCode.INSUFFICIENT_HOLDINGS);

        assertThat(orderRepository.count()).isZero();
        assertThat(holding(accountId).getReservedQuantity()).isZero();
    }

    @Test
    @DisplayName("거래소가 매도 주문을 거부하면 묶었던 보유 주식이 풀린다")
    void sellRejectedByExchange_holdingsReleased() {
        giveHoldings(account(), 10L);
        given(exchangeClient.placeOrder(any())).willThrow(new ExchangeRejectedException(
                HttpClientErrorException.create(HttpStatus.BAD_REQUEST, "Bad Request", null, null, null)));

        assertErrorCode(() -> orderService.placeOrder(userId, STOCK_CODE, OrderSide.SELL, 70_000L, 4L),
                ErrorCode.EXCHANGE_REJECTED_ORDER);

        assertThat(orderRepository.findAll()).extracting(Order::getStatus).containsExactly(OrderStatus.REJECTED);
        assertThat(holding(accountId).getReservedQuantity()).isZero();
    }

    @Test
    @DisplayName("주문 가능 금액이 부족하면 INSUFFICIENT_BALANCE로 거부되고 주문 저장도 거래소 호출도 없다")
    void insufficientBalance_rejected() {
        assertErrorCode(() -> orderService.placeOrder(userId, STOCK_CODE, OrderSide.BUY, 100_001L, 10L),
                ErrorCode.INSUFFICIENT_BALANCE);

        assertThat(orderRepository.count()).isZero();
        assertThat(account().getReserved()).isZero();
        verify(exchangeClient, never()).placeOrder(any());
    }

    @Test
    @DisplayName("계좌가 없는 사용자면 ACCOUNT_NOT_FOUND로 거부된다")
    void unknownAccount_notFound() {
        assertErrorCode(() -> orderService.placeOrder(userId + 1000, STOCK_CODE, OrderSide.BUY, 70_000L, 10L),
                ErrorCode.ACCOUNT_NOT_FOUND);
    }

    @Test
    @DisplayName("거래소가 429로 거부하면 주문은 REJECTED가 되고 묶인 금액이 풀린다")
    void exchangeTooManyRequests_rejectedAndReleased() {
        given(exchangeClient.placeOrder(any())).willThrow(new ExchangeRejectedException(
                HttpClientErrorException.create(HttpStatus.TOO_MANY_REQUESTS, "Too Many Requests", null, null, null)));

        assertErrorCode(() -> orderService.placeOrder(userId, STOCK_CODE, OrderSide.BUY, 70_000L, 10L),
                ErrorCode.ORDER_REJECTED_BY_EXCHANGE);

        assertThat(orderRepository.findAll()).extracting(Order::getStatus).containsExactly(OrderStatus.REJECTED);
        assertThat(account().getReserved()).isZero();
    }

    @Test
    @DisplayName("거래소가 400으로 거부하면 EXCHANGE_REJECTED_ORDER이고 묶인 금액이 풀린다")
    void exchangeBadRequest_rejectedAndReleased() {
        given(exchangeClient.placeOrder(any())).willThrow(new ExchangeRejectedException(
                HttpClientErrorException.create(HttpStatus.BAD_REQUEST, "Bad Request", null, null, null)));

        assertErrorCode(() -> orderService.placeOrder(userId, STOCK_CODE, OrderSide.BUY, 70_000L, 10L),
                ErrorCode.EXCHANGE_REJECTED_ORDER);

        assertThat(orderRepository.findAll()).extracting(Order::getStatus).containsExactly(OrderStatus.REJECTED);
        assertThat(account().getReserved()).isZero();
    }

    @Test
    @DisplayName("거래소 응답을 받지 못하면 EXCHANGE_UNAVAILABLE이고 주문은 PENDING_NEW, 묶인 금액은 그대로 남는다")
    void exchangeUnavailable_pendingKept() {
        given(exchangeClient.placeOrder(any())).willThrow(new ExchangeCallFailedException(new ResourceAccessException("timeout")));

        assertErrorCode(() -> orderService.placeOrder(userId, STOCK_CODE, OrderSide.BUY, 70_000L, 10L),
                ErrorCode.EXCHANGE_UNAVAILABLE);

        assertThat(orderRepository.findAll()).extracting(Order::getStatus).containsExactly(OrderStatus.PENDING_NEW);
        assertThat(account().getReserved()).isEqualTo(700_000L);
    }

    @Test
    @DisplayName("거래소가 409로 거부하면 이미 받은 주문일 수 있으니 PENDING_NEW와 묶인 금액을 그대로 둔다")
    void exchangeConflict_pendingKept() {
        given(exchangeClient.placeOrder(any())).willThrow(new ExchangeRejectedException(
                HttpClientErrorException.create(HttpStatus.CONFLICT, "Conflict", null, null, null)));

        assertErrorCode(() -> orderService.placeOrder(userId, STOCK_CODE, OrderSide.BUY, 70_000L, 10L),
                ErrorCode.EXCHANGE_UNAVAILABLE);

        assertThat(orderRepository.findAll()).extracting(Order::getStatus).containsExactly(OrderStatus.PENDING_NEW);
        assertThat(account().getReserved()).isEqualTo(700_000L);
    }

    private Account createAccount(String email, String accountNumber, long deposit) {
        User user = userRepository.save(User.create(email, "홍길동", "hashed-password"));
        Account account = Account.open(user, accountNumber);
        if (deposit > 0) {
            account.deposit(deposit);
        }
        return accountRepository.save(account);
    }

    private void giveHoldings(Account account, long quantity) {
        Holding holding = Holding.open(account, STOCK_CODE);
        holding.add(quantity);
        holdingRepository.save(holding);
    }

    private Holding holding(Long accountId) {
        return holdingRepository.findByAccountIdAndStockCode(accountId, STOCK_CODE).orElseThrow();
    }

    private Account account() {
        return accountRepository.findById(accountId).orElseThrow();
    }

    private static void assertErrorCode(org.assertj.core.api.ThrowableAssert.ThrowingCallable callable, ErrorCode errorCode) {
        assertThatThrownBy(callable)
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(errorCode));
    }
}
