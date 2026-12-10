-- 부하 테스트가 끝난 뒤 증권 DB에서 실행한다.
-- 1~5번은 결과가 0건이어야 한다. 6~8번은 기대값과 같아야 한다.
-- 대사 배치가 정리할 시간을 주려고, 부하가 끝나고 20초 뒤에 실행한다.

-- 1. 계좌의 묶인 금액 = 미체결 매수 주문의 주문가 x 남은 수량 합
SELECT a.id AS account_id, a.reserved,
       COALESCE(SUM(o.price * o.remaining_quantity), 0) AS expected
FROM accounts a
LEFT JOIN orders o ON o.account_id = a.id AND o.side = 'BUY'
     AND o.status IN ('PENDING_NEW', 'NEW', 'PARTIALLY_FILLED')
GROUP BY a.id, a.reserved
HAVING a.reserved <> expected;

-- 2. 보유 주식의 묶인 수량 = 미체결 매도 주문의 남은 수량 합
SELECT h.account_id, h.stock_code, h.reserved_quantity,
       COALESCE(SUM(o.remaining_quantity), 0) AS expected
FROM holdings h
LEFT JOIN orders o ON o.account_id = h.account_id AND o.stock_code = h.stock_code
     AND o.side = 'SELL' AND o.status IN ('PENDING_NEW', 'NEW', 'PARTIALLY_FILLED')
GROUP BY h.account_id, h.stock_code, h.reserved_quantity
HAVING h.reserved_quantity <> expected;

-- 3. 주문의 체결 수량(주문 수량 - 남은 수량) = 그 주문의 체결 내역 수량 합
SELECT o.id AS order_id, o.quantity - o.remaining_quantity AS filled,
       COALESCE(SUM(t.quantity), 0) AS traded
FROM orders o
LEFT JOIN trade_histories t ON t.order_id = o.id
GROUP BY o.id, o.quantity, o.remaining_quantity
HAVING filled <> traded;

-- 4. 상태와 남은 수량이 맞는지 (FILLED이면 남은 수량 0, 그 밖의 진행 상태면 0보다 큼)
SELECT id AS order_id, status, remaining_quantity
FROM orders
WHERE (status = 'FILLED' AND remaining_quantity <> 0)
   OR (status IN ('NEW', 'PARTIALLY_FILLED', 'PENDING_NEW') AND remaining_quantity = 0);

-- 5. 종목별 매수 체결 수량 = 매도 체결 수량
SELECT o.stock_code,
       SUM(CASE WHEN o.side = 'BUY' THEN t.quantity ELSE 0 END) AS bought,
       SUM(CASE WHEN o.side = 'SELL' THEN t.quantity ELSE 0 END) AS sold
FROM trade_histories t
JOIN orders o ON o.id = t.order_id
GROUP BY o.stock_code
HAVING bought <> sold;

-- 6. 잔고 총합은 그대로여야 한다 (모든 체결이 시드 계좌끼리 일어나므로). 기대값: 450000000000
SELECT SUM(balance) AS total_balance FROM accounts;

-- 7. 종목별 보유 주식 총합은 그대로여야 한다. 기대값: 종목마다 45000000
SELECT stock_code, SUM(quantity) AS total_quantity
FROM holdings
GROUP BY stock_code
HAVING total_quantity <> 45000000;

-- 8. 남아 있는 PENDING_NEW (거래소 수신 확인 여부별)
SELECT exchange_received_at IS NOT NULL AS received, COUNT(*) AS pending_new
FROM orders
WHERE status = 'PENDING_NEW'
GROUP BY received;

-- 참고: 체결률 = 체결 건수 / 측정 중에 보낸 주문 수. 목표 45~55%
-- 체결 1건마다 체결 내역이 매수, 매도로 2줄 생긴다.
-- 호가창 채우기 전용 계좌(401~450)의 주문은 측정 주문이 아니므로 분모에서 뺀다
SELECT (SELECT COUNT(*) FROM trade_histories) / 2 AS trades,
       (SELECT COUNT(*) FROM orders WHERE account_id <= 400) AS orders,
       ROUND((SELECT COUNT(*) FROM trade_histories) / 2
             / (SELECT COUNT(*) FROM orders WHERE account_id <= 400) * 100, 1) AS fill_rate_pct;
