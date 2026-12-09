package com.sangyunpark99.securitiesserver.holding.repository;

import com.sangyunpark99.securitiesserver.holding.Holding;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface HoldingRepository extends JpaRepository<Holding, Long> {

    Optional<Holding> findByAccountIdAndStockCode(Long accountId, String stockCode);

    List<Holding> findByAccountIdOrderByStockCode(Long accountId);
}
