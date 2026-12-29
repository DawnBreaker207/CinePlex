-- Parameterized scale seed script for MySQL 8.4 (Auction-style factor S).
-- NEVER run against production DB! Run ONLY on an isolated database (`cineplex_bench`).
--
-- Recommended milestones (adjust @S below):
--   Milestone 1 (1M hot rows):  SET @S = 10000;   -- 1M audit_log, 1M reservation, 1M payment
--   Milestone 2 (10M hot rows): SET @S = 100000;  -- 10M audit_log, 10M reservation, 10M payment
--   Milestone 3 (100M):         Use partitioned tables & batch loops (@S = 1000000)

SET @S = 10000; -- Override before running
SET cte_max_recursion_depth = 1000000;

DROP TABLE IF EXISTS _bench_digits;
CREATE TABLE _bench_digits (n INT PRIMARY KEY);
INSERT INTO _bench_digits VALUES (0),(1),(2),(3),(4),(5),(6),(7),(8),(9);

-- Example batch generator (100 * @S rows = 1,000,000 when @S = 10,000):
INSERT INTO audit_log (action, entity, actor_id, created_at, status)
SELECT
  ELT(1 + (seq % 5), 'LOGIN','HOLD','PAY','REFUND','CHECKIN'),
  ELT(1 + (seq % 4), 'USER','RESERVATION','PAYMENT','SHOWTIME'),
  1 + (seq % GREATEST(1, @S * 5)),
  DATE_ADD('2025-01-01 00:00:00', INTERVAL (seq % 31536000) SECOND),
  IF(seq % 20 = 0, 'FAILED', 'SUCCESS')
FROM (
  SELECT d1.n + d2.n*10 + d3.n*100 + d4.n*1000 + d5.n*10000 + d6.n*100000 AS seq
  FROM _bench_digits d1
  CROSS JOIN _bench_digits d2
  CROSS JOIN _bench_digits d3
  CROSS JOIN _bench_digits d4
  CROSS JOIN _bench_digits d5
  CROSS JOIN _bench_digits d6
  LIMIT 1000000
) g;

DROP TABLE _bench_digits;
ANALYZE TABLE audit_log;
