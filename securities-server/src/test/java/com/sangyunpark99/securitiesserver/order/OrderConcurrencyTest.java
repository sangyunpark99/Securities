package com.sangyunpark99.securitiesserver.order;

import com.sangyunpark99.common.OrderSide;
import com.sangyunpark99.securitiesserver.account.Account;
import com.sangyunpark99.securitiesserver.account.repository.AccountRepository;
import com.sangyunpark99.securitiesserver.exception.BusinessException;
import com.sangyunpark99.securitiesserver.order.exchange.ExchangeClient;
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
        accountRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    @DisplayName("동시에 주문해도 묶인 금액은 접수된 주문 금액의 합과 같고, 데드락 없이 충돌한 주문만 실패한다")
    void concurrentBuys_reserveOnlyAffordableAmount() throws Exception {
        Map<String, AtomicInteger> outcomes = runConcurrently(THREADS,
                () -> orderService.placeOrder(userId, STOCK_CODE, OrderSide.BUY, PRICE, 1L));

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

    private static Map<String, AtomicInteger> runConcurrently(int threads, Runnable task) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        Map<String, AtomicInteger> outcomes = new ConcurrentHashMap<>();

        List<Future<?>> futures = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            futures.add(executor.submit(() -> {
                ready.countDown();
                start.await();
                String outcome;
                try {
                    task.run();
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
