package com.sangyunpark99.exchangeserver.order;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Entity
@Table(name = "received_orders")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ReceivedOrder {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private Long orderId;

    @Column(nullable = false)
    private boolean closed;

    @Column(nullable = false)
    private LocalDateTime receivedAt;

    private ReceivedOrder(Long orderId, boolean closed) {
        this.orderId = orderId;
        this.closed = closed;
        this.receivedAt = LocalDateTime.now();
    }

    public static ReceivedOrder received(long orderId) {
        return new ReceivedOrder(orderId, false);
    }

    public static ReceivedOrder closed(long orderId) {
        return new ReceivedOrder(orderId, true);
    }

    public void close() {
        this.closed = true;
    }
}
