package com.sangyunpark99.exchangeserver.order;

import com.sangyunpark99.exchangeserver.exception.ErrorCode;
import com.sangyunpark99.exchangeserver.exception.OrderException;
import com.sangyunpark99.exchangeserver.order.repository.ReceivedOrderRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.mock;

@DataJpaTest
@Import(ReceivedOrderService.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class ReceivedOrderServiceTest {

    @Autowired
    private ReceivedOrderService receivedOrderService;

    @Autowired
    private ReceivedOrderRepository receivedOrderRepository;

    @AfterEach
    void tearDown() {
        receivedOrderRepository.deleteAll();
    }

    @Test
    @DisplayName("처음 받는 주문 번호는 등록된다")
    void newOrderId_registered() {
        assertThat(receivedOrderService.register(1L)).isTrue();
    }

    @Test
    @DisplayName("이미 등록된 주문 번호는 다시 등록되지 않는다")
    void duplicateOrderId_notRegistered() {
        receivedOrderService.register(1L);

        assertThat(receivedOrderService.register(1L)).isFalse();
    }

    @Test
    @DisplayName("같은 주문 번호가 동시에 여러 번 들어와도 하나만 등록된다")
    void sameOrderIdConcurrently_onlyOneRegistered() throws Exception {
        int threads = 10;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Boolean>> results = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            results.add(executor.submit(() -> {
                start.await();
                return receivedOrderService.register(1L);
            }));
        }

        start.countDown();
        int registered = 0;
        for (Future<Boolean> result : results) {
            if (result.get()) {
                registered++;
            }
        }
        executor.shutdown();

        assertThat(registered).isEqualTo(1);
    }

    @Test
    @DisplayName("받은 주문 번호를 조회하면 RECEIVED다")
    void inquireRegistered_received() {
        receivedOrderService.register(1L);

        assertThat(receivedOrderService.inquire(1L)).isEqualTo(OrderReceiptStatus.RECEIVED);
    }

    @Test
    @DisplayName("받지 않은 주문 번호를 조회하면 UNKNOWN이고, 그 번호는 막혀서 나중에 등록되지 않는다")
    void inquireUnknown_closed() {
        assertThat(receivedOrderService.inquire(1L)).isEqualTo(OrderReceiptStatus.UNKNOWN);

        assertThat(receivedOrderService.register(1L)).isFalse();
        assertThat(receivedOrderService.inquire(1L)).isEqualTo(OrderReceiptStatus.UNKNOWN);
    }

    @Test
    @DisplayName("닫은 주문 번호를 조회하면 UNKNOWN이고, 같은 번호는 다시 등록되지 않는다")
    void closeRegistered_unknownAndBlocked() {
        receivedOrderService.register(1L);

        receivedOrderService.close(1L);

        assertThat(receivedOrderService.inquire(1L)).isEqualTo(OrderReceiptStatus.UNKNOWN);
        assertThat(receivedOrderService.register(1L)).isFalse();
    }

    @Test
    @DisplayName("주문 번호를 닫다가 DB 오류가 나도 예외를 던지지 않는다")
    void closeStorageFailure_notThrown() {
        ReceivedOrderRepository failingRepository = mock(ReceivedOrderRepository.class);
        willThrow(new DataAccessResourceFailureException("db down")).given(failingRepository).findByOrderId(any());
        ReceivedOrderService service = new ReceivedOrderService(failingRepository);

        service.close(1L);
    }

    @Test
    @DisplayName("DB에 저장하지 못하면 ORDER_STORAGE_FAILED 예외가 발생한다")
    void storageFailure_throws() {
        ReceivedOrderRepository failingRepository = mock(ReceivedOrderRepository.class);
        willThrow(new DataAccessResourceFailureException("DB 연결 실패"))
                .given(failingRepository).saveAndFlush(any());

        assertThatThrownBy(() -> new ReceivedOrderService(failingRepository).register(1L))
                .isInstanceOfSatisfying(OrderException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.ORDER_STORAGE_FAILED));
    }
}
