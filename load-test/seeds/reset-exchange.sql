-- 거래소 DB 초기화. 호가창은 메모리에 있으므로 실행 후 거래소 서버를 재시작한다.
TRUNCATE TABLE received_orders;
SELECT COUNT(*) AS received_orders FROM received_orders;
