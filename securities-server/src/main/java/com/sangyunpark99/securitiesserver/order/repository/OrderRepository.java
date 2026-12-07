package com.sangyunpark99.securitiesserver.order.repository;

import com.sangyunpark99.securitiesserver.order.Order;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrderRepository extends JpaRepository<Order, Long> {
}
