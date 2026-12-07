package com.sangyunpark99.securitiesserver.account;

import com.sangyunpark99.securitiesserver.exception.BusinessException;
import com.sangyunpark99.securitiesserver.exception.ErrorCode;
import com.sangyunpark99.securitiesserver.user.User;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Entity
@Table(name = "accounts")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Account {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String accountNumber;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    private User user;

    @Column(nullable = false)
    private long balance;

    @Column(nullable = false)
    private long reserved;

    @Version
    private long version;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    private Account(String accountNumber, User user, LocalDateTime createdAt) {
        this.accountNumber = accountNumber;
        this.user = user;
        this.balance = 0L;
        this.reserved = 0L;
        this.createdAt = createdAt;
    }

    public static Account open(User user, String accountNumber) {
        checkUser(user);
        checkAccountNumber(accountNumber);
        return new Account(accountNumber, user, LocalDateTime.now());
    }

    public void deposit(long amount) {
        if(amount <= 0) {
            throw new BusinessException(ErrorCode.INVALID_DEPOSIT_AMOUNT);
        }

        try {
            this.balance = Math.addExact(this.balance, amount);
        } catch (ArithmeticException e) {
            throw new BusinessException(ErrorCode.BALANCE_LIMIT_EXCEEDED);
        }
    }

    public void reserve(long amount) {
        checkPositive(amount);
        if(getAvailable() < amount) {
            throw new BusinessException(ErrorCode.INSUFFICIENT_BALANCE);
        }
        this.reserved += amount;
    }

    public void release(long amount) {
        checkPositive(amount);
        if(reserved < amount) {
            throw new BusinessException(ErrorCode.RESERVED_AMOUNT_EXCEEDED);
        }
        this.reserved -= amount;
    }

    public void settleBuy(long reservedAmount, long cost) {
        release(reservedAmount);
        checkPositive(cost);
        this.balance -= cost;
    }

    public void settleSell(long proceeds) {
        checkPositive(proceeds);
        try {
            this.balance = Math.addExact(this.balance, proceeds);
        } catch (ArithmeticException e) {
            throw new BusinessException(ErrorCode.BALANCE_LIMIT_EXCEEDED);
        }
    }

    public long getAvailable() {
        return balance - reserved;
    }

    private static void checkPositive(long amount) {
        if(amount <= 0) {
            throw new BusinessException(ErrorCode.INVALID_AMOUNT);
        }
    }

    private static void checkUser(User user) {
        if(user == null) {
            throw new BusinessException(ErrorCode.ACCOUNT_OWNER_REQUIRED);
        }
    }

    private static void checkAccountNumber(String accountNumber) {
        if(accountNumber == null || accountNumber.isBlank()) {
            throw new BusinessException(ErrorCode.INVALID_ACCOUNT_NUMBER);
        }
    }
}
