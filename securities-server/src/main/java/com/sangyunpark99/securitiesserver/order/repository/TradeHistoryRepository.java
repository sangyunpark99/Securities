package com.sangyunpark99.securitiesserver.order.repository;

import com.sangyunpark99.securitiesserver.order.TradeHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TradeHistoryRepository extends JpaRepository<TradeHistory, Long> {

    List<TradeHistory> findByOrderId(Long orderId);
}
