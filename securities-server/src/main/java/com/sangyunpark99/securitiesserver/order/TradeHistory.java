package com.sangyunpark99.securitiesserver.order;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

@Entity
@Table(name = "trade_histories")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TradeHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id", nullable = false)
    private Order order;

    @Column(nullable = false)
    private long price;

    @Column(nullable = false)
    private long quantity;

    @Column(nullable = false)
    private LocalDateTime tradedAt;

    private TradeHistory(Order order, long price, long quantity, LocalDateTime tradedAt) {
        this.order = order;
        this.price = price;
        this.quantity = quantity;
        this.tradedAt = tradedAt;
    }

    public static TradeHistory of(Order order, long price, long quantity, long epochMillis) {
        LocalDateTime tradedAt = LocalDateTime.ofInstant(Instant.ofEpochMilli(epochMillis), ZoneId.systemDefault());
        return new TradeHistory(order, price, quantity, tradedAt);
    }
}
