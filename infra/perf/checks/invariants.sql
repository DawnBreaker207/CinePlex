-- CinePlex Database Invariants Checker (ported from Auction perf/checks/invariants.sql)
-- Every query MUST return 0 rows on a healthy database after race, load, chaos, or E2E runs.

-- I1: No seat_instance double-sold by multiple tickets
SELECT 'I1_DOUBLE_SOLD_SEAT' AS invariant_code,
       t.seat_instance_id AS entity_id,
       COUNT(*) AS violation_count
FROM ticket t
GROUP BY t.seat_instance_id
HAVING COUNT(*) > 1;

-- I2: Every CONFIRMED reservation must be marked is_paid = 1 and have at least one ticket
SELECT 'I2_CONFIRMED_UNPAID_OR_NO_TICKET' AS invariant_code,
       r.reservation_code AS entity_id,
       COUNT(t.id) AS ticket_count
FROM reservation r
LEFT JOIN ticket t ON t.reservation_id = r.id
WHERE r.status = 'CONFIRMED'
  AND r.is_deleted = 0
GROUP BY r.id, r.reservation_code, r.is_paid
HAVING r.is_paid = 0 OR COUNT(t.id) = 0;

-- I3: Every PAID payment must have paid_at IS NOT NULL; non-PAID must not hold stale PAID timestamp
SELECT 'I3_PAYMENT_PAID_AT_MISMATCH' AS invariant_code,
       p.txn_ref AS entity_id,
       p.status AS detail
FROM payment p
WHERE (p.status = 'PAID' AND p.paid_at IS NULL)
   OR (p.status IN ('PENDING', 'FAILED') AND p.paid_at IS NOT NULL);

-- I4: reservation.combo_amount must equal SUM(reservation_combos.subtotal)
SELECT 'I4_COMBO_AMOUNT_DRIFT' AS invariant_code,
       r.reservation_code AS entity_id,
       (r.combo_amount - COALESCE(SUM(rc.subtotal), 0)) AS drift
FROM reservation r
LEFT JOIN reservation_combos rc ON rc.reservation_id = r.id
GROUP BY r.id, r.reservation_code, r.combo_amount
HAVING r.combo_amount <> COALESCE(SUM(rc.subtotal), 0);

-- I5: Every audit_log row must have a 64-char SHA-256 entry_hash
SELECT 'I5_AUDIT_MISSING_HASH' AS invariant_code,
       CAST(a.id AS CHAR) AS entity_id,
       CHAR_LENGTH(COALESCE(a.entry_hash, '')) AS hash_len
FROM audit_log a
WHERE a.entry_hash IS NULL OR CHAR_LENGTH(a.entry_hash) <> 64;

-- I6: Non-CONFIRMED reservations must never hold is_paid = 1
SELECT 'I6_UNCONFIRMED_PAID_FLAG' AS invariant_code,
       r.reservation_code AS entity_id,
       r.status AS detail
FROM reservation r
WHERE r.status <> 'CONFIRMED' AND r.is_paid = 1;
