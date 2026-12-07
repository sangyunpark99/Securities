package com.sangyunpark99.securitiesserver.holding;

import com.sangyunpark99.securitiesserver.account.Account;
import com.sangyunpark99.securitiesserver.exception.BusinessException;
import com.sangyunpark99.securitiesserver.exception.ErrorCode;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "holdings", uniqueConstraints = @UniqueConstraint(columnNames = {"account_id", "stock_code"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Holding {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "account_id", nullable = false)
    private Account account;

    @Column(nullable = false)
    private String stockCode;

    @Column(nullable = false)
    private long quantity;

    @Column(nullable = false)
    private long reservedQuantity;

    @Version
    private long version;

    private Holding(Account account, String stockCode) {
        this.account = account;
        this.stockCode = stockCode;
        this.quantity = 0L;
        this.reservedQuantity = 0L;
    }

    public static Holding open(Account account, String stockCode) {
        if(account == null) {
            throw new BusinessException(ErrorCode.HOLDING_ACCOUNT_REQUIRED);
        }
        if(stockCode == null || stockCode.isBlank()) {
            throw new BusinessException(ErrorCode.INVALID_STOCK_CODE);
        }
        return new Holding(account, stockCode);
    }

    public void add(long quantity) {
        checkPositive(quantity);
        try {
            this.quantity = Math.addExact(this.quantity, quantity);
        } catch (ArithmeticException e) {
            throw new BusinessException(ErrorCode.HOLDING_LIMIT_EXCEEDED);
        }
    }

    public void reserve(long quantity) {
        checkPositive(quantity);
        if(getAvailableQuantity() < quantity) {
            throw new BusinessException(ErrorCode.INSUFFICIENT_HOLDINGS);
        }
        this.reservedQuantity += quantity;
    }

    public void release(long quantity) {
        checkPositive(quantity);
        if(reservedQuantity < quantity) {
            throw new BusinessException(ErrorCode.RESERVED_QUANTITY_EXCEEDED);
        }
        this.reservedQuantity -= quantity;
    }

    public void settleSell(long quantity) {
        release(quantity);
        this.quantity -= quantity;
    }

    public long getAvailableQuantity() {
        return quantity - reservedQuantity;
    }

    private static void checkPositive(long quantity) {
        if(quantity <= 0) {
            throw new BusinessException(ErrorCode.INVALID_HOLDING_QUANTITY);
        }
    }
}
