package com.sangyunpark99.exchangeserver;

import com.sangyunpark99.common.TradeEvent;
import com.sangyunpark99.exchangeserver.exception.ErrorCode;
import com.sangyunpark99.exchangeserver.exception.OrderException;
import com.sangyunpark99.exchangeserver.order.MatchingWorker;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.RejectedExecutionException;

import static com.sangyunpark99.exchangeserver.OrderFixture.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MatchingWorkerCancelTest {

    private MatchingWorker worker;

    @BeforeEach
    void setUp() {
        worker = new MatchingWorker("test-worker", 100);
    }

    @AfterEach
    void tearDown() {
        worker.shutdown();
    }

    @Test
    @Timeout(1)
    @DisplayName("호가창에 남은 주문을 취소하면 성공으로 완료되고 이후 체결되지 않는다")
    void cancelRestingOrder_completesAndNotMatched() {
        worker.submit(limitBuy(1L, 10_000L, 10L)).join();

        CompletableFuture<Void> cancel = worker.cancel(STOCK_CODE, 1L);

        assertThat(cancel.join()).isNull();
        assertThat(worker.submit(limitSell(2L, 10_000L, 10L)).join()).isEmpty();
    }

    @Test
    @Timeout(1)
    @DisplayName("결과를 기다리지 않고 주문 뒤에 바로 취소를 보내도 주문이 먼저 처리된 뒤 취소된다")
    void cancelRightAfterOrder_processedInOrder() {
        worker.submit(limitBuy(1L, 10_000L, 10L));

        CompletableFuture<Void> cancel = worker.cancel(STOCK_CODE, 1L);

        assertThat(cancel.join()).isNull();
        assertThat(worker.submit(limitSell(2L, 10_000L, 10L)).join()).isEmpty();
    }

    @Test
    @Timeout(1)
    @DisplayName("주문이 한 번도 없던 종목의 주문을 취소하면 ORDER_NOT_FOUND로 완료된다")
    void unknownStock_notFound() {
        CompletableFuture<Void> cancel = worker.cancel("000660", 1L);

        assertThatThrownBy(cancel::join)
                .isInstanceOf(CompletionException.class)
                .cause()
                .isInstanceOfSatisfying(OrderException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.ORDER_NOT_FOUND));
    }

    @Test
    @Timeout(1)
    @DisplayName("다른 종목 코드로 취소하면 주문을 찾지 못하고 원래 주문은 그대로 남는다")
    void wrongStockCode_notFoundAndOrderKept() {
        worker.submit(limitBuy("005930", 1L, 10_000L, 10L)).join();
        worker.submit(limitBuy("000660", 2L, 10_000L, 1L)).join();

        CompletableFuture<Void> cancel = worker.cancel("000660", 1L);

        assertThatThrownBy(cancel::join)
                .isInstanceOf(CompletionException.class)
                .hasCauseInstanceOf(OrderException.class);
        List<TradeEvent> trades = worker.submit(limitSell("005930", 3L, 10_000L, 10L)).join();
        assertThat(trades).extracting(TradeEvent::buyOrderId).containsExactly(1L);
    }

    @Test
    @DisplayName("종료된 뒤 취소를 보내면 RejectedExecutionException으로 바로 완료된다")
    void cancelAfterShutdown_rejected() {
        worker.shutdown();

        CompletableFuture<Void> cancel = worker.cancel(STOCK_CODE, 1L);

        assertThat(cancel.isCompletedExceptionally()).isTrue();
        assertThatThrownBy(cancel::join)
                .isInstanceOf(CompletionException.class)
                .hasCauseInstanceOf(RejectedExecutionException.class);
    }
}
