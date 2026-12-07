package com.sangyunpark99.securitiesserver.order;

import com.sangyunpark99.common.OrderSide;
import com.sangyunpark99.common.OrderType;
import com.sangyunpark99.securitiesserver.account.Account;
import com.sangyunpark99.securitiesserver.exception.BusinessException;
import com.sangyunpark99.securitiesserver.exception.ErrorCode;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Entity
@Table(name = "orders")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Order {

    private static final long MARKET_PRICE = 0L;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "account_id", nullable = false)
    private Account account;

    @Column(nullable = false)
    private String stockCode;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private OrderSide side;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private OrderType type;

    @Column(nullable = false)
    private long price;

    @Column(nullable = false)
    private long quantity;

    @Column(nullable = false)
    private long remainingQuantity;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private OrderStatus status;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    private Order(Account account, String stockCode, OrderSide side, OrderType type, long price, long quantity, LocalDateTime createdAt) {
        this.account = account;
        this.stockCode = stockCode;
        this.side = side;
        this.type = type;
        this.price = price;
        this.quantity = quantity;
        this.remainingQuantity = quantity;
        this.status = OrderStatus.PENDING_NEW;
        this.createdAt = createdAt;
    }

    public static Order limit(Account account, String stockCode, OrderSide side, long price, long quantity) {
        checkCommon(account, stockCode, side, quantity);
        if(price <= 0) {
            throw new BusinessException(ErrorCode.INVALID_LIMIT_PRICE);
        }
        return new Order(account, stockCode, side, OrderType.LIMIT, price, quantity, LocalDateTime.now());
    }

    public static Order market(Account account, String stockCode, OrderSide side, long quantity) {
        checkCommon(account, stockCode, side, quantity);
        return new Order(account, stockCode, side, OrderType.MARKET, MARKET_PRICE, quantity, LocalDateTime.now());
    }

    public static Order create(Account account, String stockCode, OrderSide side, OrderType type, long price, long quantity) {
        if(type == null) {
            throw new BusinessException(ErrorCode.ORDER_TYPE_REQUIRED);
        }
        if(type == OrderType.MARKET && price != MARKET_PRICE) {
            throw new BusinessException(ErrorCode.INVALID_MARKET_PRICE);
        }
        return type == OrderType.LIMIT
                ? limit(account, stockCode, side, price, quantity)
                : market(account, stockCode, side, quantity);
    }

    public boolean isBuy() {
        return side == OrderSide.BUY;
    }

    public long reservedAmountFor(long quantity) {
        try {
            return Math.multiplyExact(price, quantity);
        } catch (ArithmeticException e) {
            throw new BusinessException(ErrorCode.ORDER_AMOUNT_OVERFLOW);
        }
    }

    public void fill(long filledQuantity) {
        if(filledQuantity <= 0 || filledQuantity > remainingQuantity) {
            throw new BusinessException(ErrorCode.INVALID_FILL_QUANTITY);
        }
        this.remainingQuantity -= filledQuantity;
        this.status = remainingQuantity == 0 ? OrderStatus.FILLED : OrderStatus.PARTIALLY_FILLED;
    }

    public void accept() {
        if(status == OrderStatus.PENDING_NEW) {
            this.status = OrderStatus.NEW;
        }
    }

    public void expireRemaining() {
        if(remainingQuantity > 0) {
            this.status = OrderStatus.EXPIRED;
        }
    }

    public void reject() {
        this.status = OrderStatus.REJECTED;
    }

    public long getFilledQuantity() {
        return quantity - remainingQuantity;
    }

    private static void checkCommon(Account account, String stockCode, OrderSide side, long quantity) {
        if(account == null) {
            throw new BusinessException(ErrorCode.ORDER_ACCOUNT_REQUIRED);
        }
        if(stockCode == null || stockCode.isBlank()) {
            throw new BusinessException(ErrorCode.INVALID_STOCK_CODE);
        }
        if(side == null) {
            throw new BusinessException(ErrorCode.ORDER_SIDE_REQUIRED);
        }
        if(quantity <= 0) {
            throw new BusinessException(ErrorCode.INVALID_ORDER_QUANTITY);
        }
    }
}
