package com.sangyunpark99.securitiesserver.order;

import com.sangyunpark99.common.OrderSide;
import com.sangyunpark99.common.OrderType;
import com.sangyunpark99.common.TradeEvent;
import com.sangyunpark99.securitiesserver.account.Account;
import com.sangyunpark99.securitiesserver.account.repository.AccountRepository;
import com.sangyunpark99.securitiesserver.exception.BusinessException;
import com.sangyunpark99.securitiesserver.exception.ErrorCode;
import com.sangyunpark99.securitiesserver.order.exchange.ExchangeCallFailedException;
import com.sangyunpark99.securitiesserver.order.exchange.ExchangeClient;
import com.sangyunpark99.securitiesserver.order.exchange.ExchangeOrderRequest;
import com.sangyunpark99.securitiesserver.order.exchange.ExchangeRejectedException;
import com.sangyunpark99.securitiesserver.order.repository.OrderRepository;
import com.sangyunpark99.securitiesserver.order.repository.TradeHistoryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;

@Service
@RequiredArgsConstructor
public class OrderService {

    private final AccountRepository accountRepository;
    private final OrderRepository orderRepository;
    private final TradeHistoryRepository tradeHistoryRepository;
    private final ExchangeClient exchangeClient;
    private final TransactionTemplate transactionTemplate;

    public OrderResult placeOrder(Long accountId, String stockCode, OrderSide side, OrderType type, long price, long quantity) {
        ExchangeOrderRequest request = transactionTemplate.execute(status ->
                accept(accountId, stockCode, side, type, price, quantity));

        List<TradeEvent> trades;
        try {
            trades = exchangeClient.placeOrder(request);
        } catch (ExchangeRejectedException e) {
            transactionTemplate.executeWithoutResult(status -> reject(request.orderId()));
            throw new BusinessException(e.isTooManyRequests()
                    ? ErrorCode.ORDER_REJECTED_BY_EXCHANGE
                    : ErrorCode.EXCHANGE_REJECTED_ORDER);
        } catch (ExchangeCallFailedException e) {
            throw new BusinessException(ErrorCode.EXCHANGE_UNAVAILABLE);
        }

        return transactionTemplate.execute(status -> applyTrades(request.orderId(), trades));
    }

    private ExchangeOrderRequest accept(Long accountId, String stockCode, OrderSide side, OrderType type, long price, long quantity) {
        Account account = accountRepository.findById(accountId)
                .orElseThrow(() -> new BusinessException(ErrorCode.ACCOUNT_NOT_FOUND));

        Order order = Order.create(account, stockCode, side, type, price, quantity);
        if (order.getType() == OrderType.MARKET && order.isBuy()) {
            throw new BusinessException(ErrorCode.UNSUPPORTED_MARKET_BUY);
        }
        if (order.isBuy()) {
            account.reserve(order.reservedAmountFor(order.getQuantity()));
        }
        orderRepository.save(order);

        return new ExchangeOrderRequest(order.getId(), order.getStockCode(), order.getSide(), order.getType(),
                order.getPrice(), order.getQuantity());
    }

    private void reject(Long orderId) {
        Order order = findOrder(orderId);
        if (order.isBuy()) {
            order.getAccount().release(order.reservedAmountFor(order.getRemainingQuantity()));
        }
        order.reject();
    }

    private OrderResult applyTrades(Long orderId, List<TradeEvent> trades) {
        for (TradeEvent trade : trades) {
            applyFill(trade.buyOrderId(), trade);
            applyFill(trade.sellOrderId(), trade);
        }

        Order order = findOrder(orderId);
        order.accept();
        if (order.getType() == OrderType.MARKET) {
            order.expireRemaining();
        }
        return OrderResult.from(order);
    }

    private void applyFill(long orderId, TradeEvent trade) {
        orderRepository.findById(orderId).ifPresent(order -> {
            order.fill(trade.quantity());
            tradeHistoryRepository.save(TradeHistory.of(order, trade.price(), trade.quantity(), trade.timestamp()));

            long amount = multiply(trade.price(), trade.quantity());
            if (order.isBuy()) {
                order.getAccount().settleBuy(order.reservedAmountFor(trade.quantity()), amount);
            } else {
                order.getAccount().settleSell(amount);
            }
        });
    }

    private Order findOrder(Long orderId) {
        return orderRepository.findById(orderId)
                .orElseThrow(() -> new IllegalStateException("주문이 없습니다: " + orderId));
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
