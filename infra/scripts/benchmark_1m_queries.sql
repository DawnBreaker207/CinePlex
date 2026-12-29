-- Benchmark reference queries for 1M+ rows (run EXPLAIN ANALYZE on staging/local copy)
-- 1. Showtime lookup by room + date (overlap check)
EXPLAIN ANALYZE
SELECT id, show_date, show_time, end_time, status
FROM showtime
WHERE room_id = 1 AND show_date BETWEEN '2026-12-01' AND '2026-12-31' AND status = 'ACTIVE'
ORDER BY show_date, show_time;

-- 2. Reservation history per user (candidate for keyset pagination over OFFSET)
EXPLAIN ANALYZE
SELECT reservation_code, status, total_amount, created_at
FROM reservation
WHERE user_id = 1 AND is_deleted = 0
ORDER BY created_at DESC, id DESC
LIMIT 20;

-- 3. Audit log tail scan (verify index on created_at / entity)
EXPLAIN ANALYZE
SELECT id, action, entity, entity_id, status, created_at
FROM audit_log
WHERE entity = 'RESERVATION'
ORDER BY id DESC
LIMIT 50;

-- 4. Pending combo pickup queue
EXPLAIN ANALYZE
SELECT id, order_code, status, total_amount, created_at
FROM combo_orders
WHERE status = 'CONFIRMED'
ORDER BY created_at ASC
LIMIT 50;
