package com.sangyunpark99.exchangeserver.order.repository;

import com.sangyunpark99.exchangeserver.order.ReceivedOrder;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ReceivedOrderRepository extends JpaRepository<ReceivedOrder, Long> {

    Optional<ReceivedOrder> findByOrderId(Long orderId);
}
