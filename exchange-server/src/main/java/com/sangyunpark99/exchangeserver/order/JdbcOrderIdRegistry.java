package com.sangyunpark99.exchangeserver.order;

import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;

@Repository
@RequiredArgsConstructor
public class JdbcOrderIdRegistry implements OrderIdRegistry {

    private static final String INSERT_SQL = "INSERT INTO received_orders (order_id, received_at) VALUES (?, ?)";

    private final JdbcTemplate jdbcTemplate;

    @Override
    public boolean register(long orderId) {
        try {
            jdbcTemplate.update(INSERT_SQL, orderId, Timestamp.from(Instant.now()));
            return true;
        } catch (DuplicateKeyException e) {
            return false;
        }
    }
}
