package com.sangyunpark99.securitiesserver.order;

import com.sangyunpark99.common.OrderSide;
import com.sangyunpark99.common.OrderType;
import com.sangyunpark99.common.TradeEvent;
import com.sangyunpark99.securitiesserver.account.Account;
import com.sangyunpark99.securitiesserver.account.repository.AccountRepository;
import com.sangyunpark99.securitiesserver.exception.BusinessException;
import com.sangyunpark99.securitiesserver.exception.ErrorCode;
import com.sangyunpark99.securitiesserver.holding.Holding;
import com.sangyunpark99.securitiesserver.holding.repository.HoldingRepository;
import com.sangyunpark99.securitiesserver.notification.TradeNotification;
import com.sangyunpark99.securitiesserver.order.exchange.ExchangeCallFailedException;
import com.sangyunpark99.securitiesserver.order.exchange.ExchangeClient;
import com.sangyunpark99.securitiesserver.order.exchange.ExchangeOrderRequest;
import com.sangyunpark99.securitiesserver.order.exchange.ExchangeRejectedException;
import com.sangyunpark99.securitiesserver.order.repository.OrderRepository;
import com.sangyunpark99.securitiesserver.order.repository.TradeHistoryRepository;
import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationRegistry;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.SortedSet;
import java.util.TreeSet;

@Service
@RequiredArgsConstructor
public class OrderService {

    private static final int ACCEPT_MAX_ATTEMPTS = 3;

    private final AccountRepository accountRepository;
    private final OrderRepository orderRepository;
    private final TradeHistoryRepository tradeHistoryRepository;
    private final HoldingRepository holdingRepository;
    private final ExchangeClient exchangeClient;
    private final TransactionTemplate transactionTemplate;
    private final ApplicationEventPublisher eventPublisher;
    private final ObservationRegistry observationRegistry;

    public OrderResult placeOrder(Long userId, String stockCode, OrderSide side, long price, long quantity) {
        ExchangeOrderRequest request = acceptWithRetry(userId, stockCode, side, price, quantity);

        List<TradeEvent> trades;
        try {
            trades = exchangeClient.placeOrder(request);
        } catch (ExchangeRejectedException e) {
            if (e.isConflict()) {
                throw new BusinessException(ErrorCode.EXCHANGE_UNAVAILABLE);
            }
            transactionTemplate.executeWithoutResult(status -> reject(request.orderId()));
            throw new BusinessException(e.isTooManyRequests()
                    ? ErrorCode.ORDER_REJECTED_BY_EXCHANGE
                    : ErrorCode.EXCHANGE_REJECTED_ORDER);
        } catch (ExchangeCallFailedException e) {
            throw new BusinessException(ErrorCode.EXCHANGE_UNAVAILABLE);
        }

        return Observation.createNotStarted("order.apply-trades", observationRegistry)
                .lowCardinalityKeyValue("order.side", side.name())
                .highCardinalityKeyValue("user.id", String.valueOf(userId))
                .highCardinalityKeyValue("order.id", String.valueOf(request.orderId()))
                .highCardinalityKeyValue("trade.count", String.valueOf(trades.size()))
                .observe(() -> transactionTemplate.execute(status -> applyTrades(request.orderId(), trades)));
    }

    private ExchangeOrderRequest acceptWithRetry(Long userId, String stockCode, OrderSide side, long price, long quantity) {
        for (int attempt = 1; ; attempt++) {
            try {
                return Observation.createNotStarted("order.accept", observationRegistry)
                        .lowCardinalityKeyValue("order.side", side.name())
                        .lowCardinalityKeyValue("attempt", String.valueOf(attempt))
                        .highCardinalityKeyValue("user.id", String.valueOf(userId))
                        .observe(() -> transactionTemplate.execute(status ->
                                accept(userId, stockCode, side, price, quantity)));
            } catch (OptimisticLockingFailureException e) {
                if (attempt == ACCEPT_MAX_ATTEMPTS) {
                    throw e;
                }
            }
        }
    }

    public List<Order> findMyOrders(Long userId) {
        return orderRepository.findTop100ByAccountUserIdOrderByIdDesc(userId);
    }

    private ExchangeOrderRequest accept(Long userId, String stockCode, OrderSide side, long price, long quantity) {
        Account account = accountRepository.findByUserId(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.ACCOUNT_NOT_FOUND));

        Order order = Order.limit(account, stockCode, side, price, quantity);
        if (order.isBuy()) {
            account.reserve(order.reservedAmountFor(order.getQuantity()));
            accountRepository.flush();
        } else {
            holdingRepository.findByAccountIdAndStockCode(account.getId(), stockCode)
                    .orElseThrow(() -> new BusinessException(ErrorCode.INSUFFICIENT_HOLDINGS))
                    .reserve(order.getQuantity());
        }
        orderRepository.save(order);

        return new ExchangeOrderRequest(order.getId(), order.getStockCode(), order.getSide(), OrderType.LIMIT,
                order.getPrice(), order.getQuantity());
    }

    public void rejectPendingOrder(Long orderId) {
        transactionTemplate.executeWithoutResult(status -> reject(orderId));
    }

    public void markExchangeReceived(Long orderId) {
        transactionTemplate.executeWithoutResult(status -> {
            Order order = getOrder(lockOrders(List.of(orderId)), orderId);
            if (order.getStatus() == OrderStatus.PENDING_NEW) {
                order.markExchangeReceived();
            }
        });
    }

    private void reject(Long orderId) {
        Map<Long, Order> orders = lockOrders(List.of(orderId));
        lockAccounts(orders.values());

        Order order = getOrder(orders, orderId);
        if (order.getStatus() != OrderStatus.PENDING_NEW) {
            return;
        }
        if (order.isBuy()) {
            order.getAccount().release(order.reservedAmountFor(order.getRemainingQuantity()));
        } else {
            holdingOf(order).release(order.getRemainingQuantity());
        }
        order.reject();
    }

    private OrderResult applyTrades(Long orderId, List<TradeEvent> trades) {
        Map<Long, Order> orders = lockOrders(orderIdsOf(orderId, trades));
        lockAccounts(orders.values());

        for (TradeEvent trade : trades) {
            applyFill(orders.get(trade.buyOrderId()), trade);
            applyFill(orders.get(trade.sellOrderId()), trade);
        }

        Order order = getOrder(orders, orderId);
        order.accept();
        return OrderResult.from(order);
    }

    private static SortedSet<Long> orderIdsOf(Long orderId, List<TradeEvent> trades) {
        SortedSet<Long> orderIds = new TreeSet<>();
        orderIds.add(orderId);
        for (TradeEvent trade : trades) {
            orderIds.add(trade.buyOrderId());
            orderIds.add(trade.sellOrderId());
        }
        return orderIds;
    }

    private Map<Long, Order> lockOrders(Collection<Long> sortedOrderIds) {
        Map<Long, Order> orders = new HashMap<>();
        for (Long id : sortedOrderIds) {
            orderRepository.findForUpdateById(id).ifPresent(order -> orders.put(id, order));
        }
        return orders;
    }

    private void lockAccounts(Collection<Order> orders) {
        orders.stream()
                .map(order -> order.getAccount().getId())
                .distinct()
                .sorted()
                .forEach(accountRepository::findForUpdateById);
    }

    private void applyFill(Order order, TradeEvent trade) {
        if (order == null) {
            return;
        }

        order.fill(trade.quantity());
        tradeHistoryRepository.save(TradeHistory.of(order, trade.price(), trade.quantity(), trade.timestamp()));
        eventPublisher.publishEvent(TradeNotification.of(order, trade));

        long amount = multiply(trade.price(), trade.quantity());
        if (order.isBuy()) {
            order.getAccount().settleBuy(order.reservedAmountFor(trade.quantity()), amount);
            holdingOrOpen(order).add(trade.quantity());
        } else {
            holdingOf(order).settleSell(trade.quantity());
            order.getAccount().settleSell(amount);
        }
    }

    private Holding holdingOf(Order order) {
        return holdingRepository.findByAccountIdAndStockCode(order.getAccount().getId(), order.getStockCode())
                .orElseThrow(() -> new IllegalStateException("보유 주식이 없습니다: " + order.getId()));
    }

    private Holding holdingOrOpen(Order order) {
        return holdingRepository.findByAccountIdAndStockCode(order.getAccount().getId(), order.getStockCode())
                .orElseGet(() -> holdingRepository.save(Holding.open(order.getAccount(), order.getStockCode())));
    }

    private static Order getOrder(Map<Long, Order> orders, Long orderId) {
        Order order = orders.get(orderId);
        if (order == null) {
            throw new IllegalStateException("주문이 없습니다: " + orderId);
        }
        return order;
    }

    private static long multiply(long price, long quantity) {
        try {
            return Math.multiplyExact(price, quantity);
        } catch (ArithmeticException e) {
            throw new BusinessException(ErrorCode.ORDER_AMOUNT_OVERFLOW);
        }
    }

    public record OrderResult(Long orderId, OrderStatus status, long filledQuantity, long remainingQuantity) {

        static OrderResult from(Order order) {
            return new OrderResult(order.getId(), order.getStatus(), order.getFilledQuantity(), order.getRemainingQuantity());
        }
    }
}
