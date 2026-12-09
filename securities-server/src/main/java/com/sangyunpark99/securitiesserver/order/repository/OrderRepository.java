package com.sangyunpark99.securitiesserver.order.repository;

import com.sangyunpark99.securitiesserver.order.Order;
import com.sangyunpark99.securitiesserver.order.OrderStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface OrderRepository extends JpaRepository<Order, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Order> findForUpdateById(Long id);

    long countByStatusAndExchangeReceivedAtIsNull(OrderStatus status);

    long countByStatusAndExchangeReceivedAtIsNotNull(OrderStatus status);

    List<Order> findTop100ByAccountUserIdOrderByIdDesc(Long userId);

    List<Order> findTop100ByStatusAndExchangeReceivedAtIsNullAndCreatedAtBeforeOrderByIdAsc(OrderStatus status, LocalDateTime createdAt);
}
