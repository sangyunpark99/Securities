-- 증권 DB에서 CPU 시간을 많이 쓴 쿼리 순서. 부하 테스트 직후에 실행한다.
-- 시간 단위: 피코초를 초(1e12)와 밀리초(1e9)로 바꾼다.
-- 총시간에는 락 대기도 들어가므로, CPU 시간과 락 시간을 따로 본다.
SELECT LEFT(DIGEST_TEXT, 110)                         AS query,
       COUNT_STAR                                      AS calls,
       ROUND(SUM_CPU_TIME / 1e12, 1)                   AS cpu_s,
       ROUND(SUM_TIMER_WAIT / 1e12, 1)                 AS total_s,
       ROUND(SUM_LOCK_TIME / 1e12, 1)                  AS lock_s,
       ROUND(AVG_TIMER_WAIT / 1e9, 2)                  AS avg_ms,
       SUM_ROWS_EXAMINED                               AS rows_examined,
       SUM_ROWS_SENT + SUM_ROWS_AFFECTED               AS rows_used,
       SUM_NO_INDEX_USED                               AS no_index
FROM performance_schema.events_statements_summary_by_digest
WHERE SCHEMA_NAME = 'securities'
ORDER BY SUM_CPU_TIME DESC
LIMIT 20;

-- 전체 합계: 쿼리별 CPU 비중을 계산할 분모
SELECT SUM(COUNT_STAR) AS calls,
       ROUND(SUM(SUM_CPU_TIME) / 1e12, 1)   AS cpu_s,
       ROUND(SUM(SUM_TIMER_WAIT) / 1e12, 1) AS total_s
FROM performance_schema.events_statements_summary_by_digest
WHERE SCHEMA_NAME = 'securities';
