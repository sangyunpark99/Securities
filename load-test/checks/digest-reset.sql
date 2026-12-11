-- 증권 DB의 쿼리별 실행 통계를 비운다. 부하 테스트 직전에 실행한다.
-- events_statements_cpu는 기본으로 꺼져 있어서, 켜야 SUM_CPU_TIME이 채워진다.
UPDATE performance_schema.setup_consumers SET ENABLED = 'YES' WHERE NAME = 'events_statements_cpu';
TRUNCATE TABLE performance_schema.events_statements_summary_by_digest;
SELECT NAME, ENABLED FROM performance_schema.setup_consumers WHERE NAME IN ('events_statements_cpu', 'statements_digest');
