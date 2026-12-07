package com.sangyunpark99.securitiesserver.order;

import com.sangyunpark99.common.OrderSide;
import com.sangyunpark99.common.TradeEvent;
import com.sangyunpark99.securitiesserver.account.Account;
import com.sangyunpark99.securitiesserver.account.repository.AccountRepository;
import com.sangyunpark99.securitiesserver.exception.BusinessException;
import com.sangyunpark99.securitiesserver.holding.Holding;
import com.sangyunpark99.securitiesserver.holding.repository.HoldingRepository;
import com.sangyunpark99.securitiesserver.order.OrderService.OrderResult;
import com.sangyunpark99.securitiesserver.order.exchange.ExchangeClient;
import com.sangyunpark99.securitiesserver.order.exchange.ExchangeOrderRequest;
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
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.IntConsumer;

import static org.assertj.core.api.SoftAssertions.assertSoftly;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;

@Testcontainers
@SpringBootTest
class OrderConcurrencyTest {

    @Container
    @ServiceConnection
    static MySQLContainer<?> mysql = new MySQLContainer<>("mysql:8.4");

    private static final String STOCK_CODE = "005930";
    private static final int THREADS = 10;
    private static final long PRICE = 100_000L;
    private static final long DEPOSIT = 500_000L;
    private static final int AFFORDABLE_ORDERS = (int) (DEPOSIT / PRICE);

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

    private Long userId;
    private Long accountId;

    @BeforeEach
    void setUp() {
        given(exchangeClient.placeOrder(any())).willReturn(List.of());

        User user = userRepository.save(User.create("buyer@example.com", "홍길동", "hashed-password"));
        Account account = Account.open(user, "110-0000-0001");
        account.deposit(DEPOSIT);
        accountRepository.save(account);

        userId = user.getId();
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
    @DisplayName("동시에 주문해도 묶인 금액은 접수된 주문 금액의 합과 같고, 데드락 없이 충돌한 주문만 실패한다")
    void concurrentBuys_reserveOnlyAffordableAmount() throws Exception {
        Map<String, AtomicInteger> outcomes = runConcurrently(THREADS,
                i -> orderService.placeOrder(userId, STOCK_CODE, OrderSide.BUY, PRICE, 1L));

        Account account = accountRepository.findById(accountId).orElseThrow();
        long acceptedOrders = orderRepository.count();

        System.out.printf("[동시 주문 %d건] 결과=%s, 저장된 주문=%d, balance=%d, reserved=%d%n",
                THREADS, outcomes, acceptedOrders, account.getBalance(), account.getReserved());
        System.out.println(latestDeadlock());

        assertSoftly(softly -> {
            softly.assertThat(account.getReserved())
                    .as("묶인 금액은 접수된 주문 수 × 가격이어야 한다")
                    .isEqualTo(acceptedOrders * PRICE);
            softly.assertThat(account.getReserved())
                    .as("묶인 금액은 잔고를 넘을 수 없다")
                    .isLessThanOrEqualTo(account.getBalance());
            softly.assertThat(acceptedOrders)
                    .as("잔고로 살 수 있는 주문 수를 넘어 접수될 수 없다")
                    .isBetween(1L, (long) AFFORDABLE_ORDERS);
            softly.assertThat(outcomes.keySet())
                    .as("성공, 잔고 부족, 낙관적 락 충돌 외의 실패가 없어야 한다")
                    .isSubsetOf("SUCCESS", "INSUFFICIENT_BALANCE", "ObjectOptimisticLockingFailureException");
        });
    }

    @Test
    @DisplayName("호가창의 매도 주문 하나에 여러 매수가 동시에 체결되면 모든 체결이 매도 주문과 매도자 계좌에 반영된다")
    void concurrentFills_onSameRestingOrder_allSettled() throws Exception {
        User seller = userRepository.save(User.create("seller@example.com", "김매도", "hashed-password"));
        Account sellerAccount = accountRepository.save(Account.open(seller, "110-0000-0002"));
        Holding sellerHolding = Holding.open(sellerAccount, STOCK_CODE);
        sellerHolding.add(THREADS);
        holdingRepository.save(sellerHolding);
        OrderResult resting = orderService.placeOrder(seller.getId(), STOCK_CODE, OrderSide.SELL, PRICE, THREADS);

        List<Long> buyerIds = new ArrayList<>();
        for (int i = 0; i < THREADS; i++) {
            User buyer = userRepository.save(User.create("buyer" + i + "@example.com", "매수자" + i, "hashed-password"));
            Account buyerAccount = Account.open(buyer, String.format("110-0001-%04d", i));
            buyerAccount.deposit(PRICE);
            accountRepository.save(buyerAccount);
            buyerIds.add(buyer.getId());
        }

        given(exchangeClient.placeOrder(any())).willAnswer(invocation -> {
            ExchangeOrderRequest request = invocation.getArgument(0);
            return List.of(new TradeEvent(request.orderId(), resting.orderId(), STOCK_CODE, PRICE, 1L,
                    System.currentTimeMillis()));
        });

        Map<String, AtomicInteger> outcomes = runConcurrently(THREADS,
                i -> orderService.placeOrder(buyerIds.get(i), STOCK_CODE, OrderSide.BUY, PRICE, 1L));

        Order sellOrder = orderRepository.findById(resting.orderId()).orElseThrow();
        Account settledSeller = accountRepository.findById(sellerAccount.getId()).orElseThrow();
        int sellTrades = tradeHistoryRepository.findByOrderId(resting.orderId()).size();
        Holding settledHolding = holdingRepository.findByAccountIdAndStockCode(sellerAccount.getId(), STOCK_CODE).orElseThrow();

        System.out.printf("[동시 체결 %d건] 결과=%s, 매도 주문 상태=%s, 남은 수량=%d, 매도자 잔고=%d, 매도 체결 내역=%d%n",
                THREADS, outcomes, sellOrder.getStatus(), sellOrder.getRemainingQuantity(),
                settledSeller.getBalance(), sellTrades);
        System.out.println(latestDeadlock());

        assertSoftly(softly -> {
            softly.assertThat(outcomes.keySet())
                    .as("거래소에서 체결된 주문은 모두 반영되어야 한다")
                    .containsOnly("SUCCESS");
            softly.assertThat(sellOrder.getRemainingQuantity())
                    .as("매도 주문의 남은 수량은 체결된 수량만큼 줄어야 한다")
                    .isZero();
            softly.assertThat(sellOrder.getStatus())
                    .isEqualTo(OrderStatus.FILLED);
            softly.assertThat(settledSeller.getBalance())
                    .as("매도자 잔고는 체결 금액의 합만큼 늘어야 한다")
                    .isEqualTo(THREADS * PRICE);
            softly.assertThat(sellTrades)
                    .as("매도 주문의 체결 내역은 체결 건수와 같아야 한다")
                    .isEqualTo(THREADS);
            softly.assertThat(settledHolding.getQuantity())
                    .as("매도자의 보유 수량은 체결 수량만큼 줄어야 한다")
                    .isZero();
            softly.assertThat(settledHolding.getReservedQuantity())
                    .as("매도자의 묶인 수량도 모두 풀려야 한다")
                    .isZero();
        });
    }

    private static String latestDeadlock() throws Exception {
        try (Connection connection = DriverManager.getConnection(mysql.getJdbcUrl(), "root", mysql.getPassword());
             Statement statement = connection.createStatement();
             ResultSet resultSet = statement.executeQuery("SHOW ENGINE INNODB STATUS")) {
            resultSet.next();
            String status = resultSet.getString("Status");

            int start = status.indexOf("LATEST DETECTED DEADLOCK");
            if (start < 0) {
                return "[데드락 없음]";
            }
            int end = status.indexOf("TRANSACTIONS\n", start);
            return status.substring(start, end < 0 ? status.length() : end);
        }
    }

    private static Map<String, AtomicInteger> runConcurrently(int threads, IntConsumer task) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        Map<String, AtomicInteger> outcomes = new ConcurrentHashMap<>();

        List<Future<?>> futures = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            int index = i;
            futures.add(executor.submit(() -> {
                ready.countDown();
                start.await();
                String outcome;
                try {
                    task.accept(index);
                    outcome = "SUCCESS";
                } catch (BusinessException e) {
                    outcome = e.getErrorCode().name();
                } catch (RuntimeException e) {
                    outcome = e.getClass().getSimpleName();
                }
                outcomes.computeIfAbsent(outcome, key -> new AtomicInteger()).incrementAndGet();
                return null;
            }));
        }

        ready.await();
        start.countDown();
        for (Future<?> future : futures) {
            future.get(30, TimeUnit.SECONDS);
        }
        executor.shutdown();
        return outcomes;
    }
}
