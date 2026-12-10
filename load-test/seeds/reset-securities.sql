-- 증권 DB 초기화와 부하 테스트용 시드
-- 계좌 1~400: k6 가상 사용자(VU) 하나가 계좌 하나를 전담한다 (같은 계좌로 동시에 주문하지 않게)
-- 계좌 401~450: 시작 전 호가창 채우기 전용 (VU와 겹치지 않아 자기 주문끼리 체결되지 않는다)
-- 모든 계좌: 잔고 10억 원, 종목 LT001~LT010을 종목당 10만 주
-- 비밀번호는 모두 loadtest1234! (BCrypt cost 4. 로그인은 측정 대상이 아니라 준비 시간을 줄이려고 낮췄다)
-- 증권 서버가 한 번 떠서 테이블을 만든 뒤에 실행한다 (ddl-auto: update)

SET FOREIGN_KEY_CHECKS = 0;
TRUNCATE TABLE trade_histories;
TRUNCATE TABLE orders;
TRUNCATE TABLE holdings;
TRUNCATE TABLE accounts;
TRUNCATE TABLE users;
SET FOREIGN_KEY_CHECKS = 1;

INSERT INTO users (id, email, name, password, created_at)
WITH RECURSIVE seq (n) AS (SELECT 1 UNION ALL SELECT n + 1 FROM seq WHERE n < 450)
SELECT n,
       CONCAT('load', n, '@test.com'),
       CONCAT('load', n),
       '$2a$04$kqbhtsGdWQdPX4hlV.kxQeYvEycuUDARIuiY6x4BjG2.02fhAZSla',
       NOW(6)
FROM seq;

INSERT INTO accounts (id, account_number, user_id, balance, reserved, version, created_at)
WITH RECURSIVE seq (n) AS (SELECT 1 UNION ALL SELECT n + 1 FROM seq WHERE n < 450)
SELECT n, CONCAT('900-', LPAD(n, 8, '0')), n, 1000000000, 0, 0, NOW(6)
FROM seq;

INSERT INTO holdings (account_id, stock_code, quantity, reserved_quantity, version)
WITH RECURSIVE seq (n) AS (SELECT 1 UNION ALL SELECT n + 1 FROM seq WHERE n < 450),
               stock (s) AS (SELECT 1 UNION ALL SELECT s + 1 FROM stock WHERE s < 10)
SELECT seq.n, CONCAT('LT', LPAD(stock.s, 3, '0')), 100000, 0, 0
FROM seq CROSS JOIN stock;

SELECT (SELECT COUNT(*) FROM users) AS users,
       (SELECT COUNT(*) FROM accounts) AS accounts,
       (SELECT COUNT(*) FROM holdings) AS holdings;
