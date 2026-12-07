CREATE TABLE IF NOT EXISTS received_orders (
    order_id    BIGINT       NOT NULL PRIMARY KEY,
    received_at TIMESTAMP(6) NOT NULL
);
