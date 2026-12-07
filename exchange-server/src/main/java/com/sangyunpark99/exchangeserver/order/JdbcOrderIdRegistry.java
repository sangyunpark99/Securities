package com.sangyunpark99.exchangeserver.order;

import com.sangyunpark99.exchangeserver.exception.ErrorCode;
import com.sangyunpark99.exchangeserver.exception.OrderException;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class JdbcOrderIdRegistry implements OrderIdRegistry {

    private static final String INSERT_SQL = "INSERT INTO received_orders (order_id) VALUES (?)";

    private final JdbcTemplate jdbcTemplate;

    @Override
    public boolean register(long orderId) {
        try {
            jdbcTemplate.update(INSERT_SQL, orderId);
            return true;
        } catch (DuplicateKeyException e) {
            return false;
        } catch (DataAccessException e) {
            throw new OrderException(ErrorCode.ORDER_STORAGE_FAILED);
        }
    }
}
