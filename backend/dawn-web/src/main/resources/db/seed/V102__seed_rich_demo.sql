-- V102__seed_rich_demo.sql: Rich, realistic demo data for Dashboard charts (6M + today),
-- POS/Cashflow, Verified Reviews, Loyalty, Waitlist, Vouchers, Audit Logs & Anomaly Flags.
-- Keeps upcoming showtimes (CURDATE() + 1 .. +6) 100% AVAILABLE.
-- Idempotent & CHECK-constraint safe.

-- 1. Backfill payment.reservation_id for V101 seed rows so DashboardRepository joins include them
UPDATE payment p
JOIN reservation r ON r.reservation_code = p.reservation_code
SET p.reservation_id = r.id
WHERE p.reservation_id IS NULL;

-- 2. Historical reservations (CURDATE() - 180 .. CURDATE() - 1) weighted for realistic cinema contrast:
--    - Weekends & prime-time (>= 18:00) have 2-3x higher volume
--    - Blockbuster movies (1, 5, 6) & central rooms (1..6) lead Top Movies / Top Theaters
INSERT IGNORE INTO reservation (
    reservation_code, user_id, showtime_id, channel, customer_name, customer_phone,
    status, total_amount, original_amount, discount_amount, combo_amount,
    is_paid, is_deleted, checked_in, checked_in_at, collected_at, created_at
)
SELECT
    x.reservation_code,
    x.user_id,
    x.showtime_id,
    x.channel,
    x.customer_name,
    x.customer_phone,
    x.status,
    0, 0, 0, 0,
    (x.status = 'CONFIRMED'),
    FALSE,
    x.checked_in,
    IF(x.checked_in = 1, x.show_ts, NULL),
    IF(x.status = 'CONFIRMED' AND (x.channel = 'COUNTER' OR MOD(x.st_id + x.seq, 3) = 0), x.created_at, NULL),
    x.created_at
FROM (
    SELECT
        st.id AS st_id,
        sl.seq,
        CONCAT('CPXR', LPAD(st.id, 6, '0'), 'S', sl.seq) AS reservation_code,
        u.id AS user_id,
        st.id AS showtime_id,
        IF(MOD(st.id + sl.seq, 4) = 0, 'COUNTER', 'ONLINE') AS channel,
        CONCAT('Guest ', u.username) AS customer_name,
        u.phone AS customer_phone,
        CASE WHEN MOD(st.id * 5 + sl.seq, 100) < 93 THEN 'CONFIRMED' ELSE 'EXPIRED' END AS status,
        CASE WHEN MOD(st.id * 5 + sl.seq, 100) < 93 AND (MOD(st.id + sl.seq, 4) = 0 OR MOD(st.id + sl.seq, 5) <> 0) THEN 1 ELSE 0 END AS checked_in,
        TIMESTAMP(st.show_date, st.show_time) AS show_ts,
        DATE_SUB(TIMESTAMP(st.show_date, st.show_time), INTERVAL (sl.seq * 17 + 20) MINUTE) AS created_at
    FROM (
        SELECT id, movie_id, room_id, show_date, show_time, ROW_NUMBER() OVER (ORDER BY show_date, id) AS rn
        FROM showtime
        WHERE show_date BETWEEN DATE_SUB(CURDATE(), INTERVAL 180 DAY) AND DATE_SUB(CURDATE(), INTERVAL 1 DAY)
    ) st
    CROSS JOIN (
        SELECT 1 AS seq UNION ALL SELECT 2 UNION ALL SELECT 3 UNION ALL SELECT 4
        UNION ALL SELECT 5 UNION ALL SELECT 6 UNION ALL SELECT 7 UNION ALL SELECT 8
    ) sl
    JOIN users u ON u.username = CONCAT('user', 1 + ((st.rn + sl.seq) MOD 5))
    WHERE (
        sl.seq <= 2
        OR (sl.seq <= 5 AND (DAYOFWEEK(st.show_date) IN (1, 7) OR st.show_time >= '18:00:00') AND st.room_id <= 6)
        OR (sl.seq <= 8 AND st.movie_id IN (1, 5, 6) AND st.room_id <= 6)
    )
) x;

-- 3. Today's showtimes (CURDATE()):
--    3a. Pick 1 today's showtime in room 2 (40 seats) and fill 100% for Waitlist demo
SET @sold_out_showtime_id = (
    SELECT MIN(id)
    FROM showtime
    WHERE show_date = CURDATE() AND room_id = 2 AND status = 'ACTIVE'
);

INSERT IGNORE INTO reservation (
    reservation_code, user_id, showtime_id, channel, customer_name, customer_phone,
    status, total_amount, original_amount, discount_amount, combo_amount,
    is_paid, is_deleted, checked_in, checked_in_at, collected_at, created_at
)
SELECT
    CONCAT('CPXFULL', LPAD(sl.seq, 2, '0')),
    u.id,
    @sold_out_showtime_id,
    IF(MOD(sl.seq, 3) = 0, 'COUNTER', 'ONLINE'),
    CONCAT('Guest ', u.username),
    u.phone,
    'CONFIRMED',
    0, 0, 0, 0,
    TRUE,
    FALSE,
    IF(MOD(sl.seq, 2) = 0, 1, 0),
    IF(MOD(sl.seq, 2) = 0, DATE_SUB(NOW(), INTERVAL sl.seq * 5 MINUTE), NULL),
    IF(MOD(sl.seq, 3) = 0, DATE_SUB(NOW(), INTERVAL sl.seq * 5 MINUTE), NULL),
    DATE_SUB(NOW(), INTERVAL (sl.seq * 7 + 10) MINUTE)
FROM (
    SELECT 1 AS seq UNION ALL SELECT 2 UNION ALL SELECT 3 UNION ALL SELECT 4 UNION ALL SELECT 5
    UNION ALL SELECT 6 UNION ALL SELECT 7 UNION ALL SELECT 8 UNION ALL SELECT 9 UNION ALL SELECT 10
    UNION ALL SELECT 11 UNION ALL SELECT 12 UNION ALL SELECT 13 UNION ALL SELECT 14 UNION ALL SELECT 15
    UNION ALL SELECT 16 UNION ALL SELECT 17 UNION ALL SELECT 18 UNION ALL SELECT 19 UNION ALL SELECT 20
) sl
JOIN users u ON u.username = CONCAT('user', 1 + (sl.seq MOD 5))
WHERE @sold_out_showtime_id IS NOT NULL;

--    3b. Fill ~20-40% of seats on other today's showtimes (leave tomorrow+ 100% untouched)
INSERT IGNORE INTO reservation (
    reservation_code, user_id, showtime_id, channel, customer_name, customer_phone,
    status, total_amount, original_amount, discount_amount, combo_amount,
    is_paid, is_deleted, checked_in, checked_in_at, collected_at, created_at
)
SELECT
    CONCAT('CPXTODAY', LPAD(st.id, 5, '0'), 'S', sl.seq),
    u.id,
    st.id,
    IF(MOD(st.id + sl.seq, 3) = 0, 'COUNTER', 'ONLINE'),
    CONCAT('Guest ', u.username),
    u.phone,
    'CONFIRMED',
    0, 0, 0, 0,
    TRUE,
    FALSE,
    IF(MOD(st.id + sl.seq, 2) = 0, 1, 0),
    IF(MOD(st.id + sl.seq, 2) = 0, DATE_SUB(NOW(), INTERVAL (sl.seq * 8) MINUTE), NULL),
    IF(MOD(st.id + sl.seq, 3) = 0, DATE_SUB(NOW(), INTERVAL (sl.seq * 8) MINUTE), NULL),
    GREATEST(TIMESTAMP(CURDATE(), '00:15:00'), DATE_SUB(NOW(), INTERVAL (sl.seq * 11 + MOD(st.id, 5) * 9) MINUTE))
FROM showtime st
CROSS JOIN (
    SELECT 1 AS seq UNION ALL SELECT 2 UNION ALL SELECT 3 UNION ALL SELECT 4
    UNION ALL SELECT 5 UNION ALL SELECT 6 UNION ALL SELECT 7 UNION ALL SELECT 8
) sl
JOIN users u ON u.username = CONCAT('user', 1 + ((st.id + sl.seq) MOD 5))
WHERE st.show_date = CURDATE()
  AND st.status = 'ACTIVE'
  AND (@sold_out_showtime_id IS NULL OR st.id <> @sold_out_showtime_id)
  AND (
      sl.seq <= 4
      OR (sl.seq <= 7 AND st.show_time >= '18:00:00')
      OR (sl.seq <= 8 AND st.movie_id IN (1, 5, 6))
  )
  AND MOD(st.id, 2) = 0;

-- 4. Assign 2 AVAILABLE seats to each newly created CONFIRMED reservation (CPXR%, CPXFULL%, CPXTODAY%)
UPDATE seat_instance si
JOIN (
    SELECT seat.si_id, rv.rid
    FROM (
        SELECT si2.id AS si_id, si2.showtime_id,
               ROW_NUMBER() OVER (PARTITION BY si2.showtime_id ORDER BY si2.id) - 1 AS sidx
        FROM seat_instance si2
        WHERE si2.status = 'AVAILABLE'
    ) seat
    JOIN (
        SELECT r.id AS rid, r.showtime_id,
               ROW_NUMBER() OVER (PARTITION BY r.showtime_id ORDER BY r.id) - 1 AS ridx
        FROM reservation r
        WHERE (r.reservation_code LIKE 'CPXR%' OR r.reservation_code LIKE 'CPXFULL%' OR r.reservation_code LIKE 'CPXTODAY%')
          AND r.status = 'CONFIRMED'
          AND NOT EXISTS (SELECT 1 FROM ticket t WHERE t.reservation_id = r.id)
    ) rv ON rv.showtime_id = seat.showtime_id AND seat.sidx DIV 2 = rv.ridx
) claimed ON claimed.si_id = si.id
SET si.status = 'BOOKED', si.reservation_id = claimed.rid;

-- 5. Create tickets for newly claimed seats
INSERT IGNORE INTO ticket (reservation_id, seat_instance_id, seat_label, ticket_type, price)
SELECT si.reservation_id,
       si.id,
       CONCAT(st.row_label, st.seat_number),
       st.seat_type,
       si.price
FROM seat_instance si
JOIN seat_template st ON st.id = si.seat_template_id
JOIN reservation r ON r.id = si.reservation_id
WHERE si.status = 'BOOKED'
  AND (r.reservation_code LIKE 'CPXR%' OR r.reservation_code LIKE 'CPXFULL%' OR r.reservation_code LIKE 'CPXTODAY%');

-- Drop any newly added CONFIRMED reservation that could not get seats
DELETE r FROM reservation r
LEFT JOIN ticket ti ON ti.reservation_id = r.id
WHERE (r.reservation_code LIKE 'CPXR%' OR r.reservation_code LIKE 'CPXFULL%' OR r.reservation_code LIKE 'CPXTODAY%')
  AND ti.id IS NULL;

-- 6. Attach combos to ~33% of new CONFIRMED reservations
INSERT IGNORE INTO reservation_combos (reservation_id, combo_id, quantity, unit_price, subtotal)
SELECT r.id,
       c.id,
       (1 + (r.id MOD 2)) AS qty,
       c.price,
       c.price * (1 + (r.id MOD 2)) AS subtotal
FROM reservation r
JOIN combos c ON c.id = ((r.id MOD 4) + 1)
WHERE (r.reservation_code LIKE 'CPXR%' OR r.reservation_code LIKE 'CPXFULL%' OR r.reservation_code LIKE 'CPXTODAY%')
  AND r.status = 'CONFIRMED'
  AND MOD(r.id, 3) = 0;

-- 7. Compute ticket + combo totals on new reservations
UPDATE reservation r
JOIN (
    SELECT ti.reservation_id, SUM(ti.price) AS ticket_amt
    FROM ticket ti
    GROUP BY ti.reservation_id
) t ON t.reservation_id = r.id
LEFT JOIN (
    SELECT rc.reservation_id, SUM(rc.subtotal) AS combo_amt
    FROM reservation_combos rc
    GROUP BY rc.reservation_id
) cb ON cb.reservation_id = r.id
SET r.combo_amount    = COALESCE(cb.combo_amt, 0),
    r.original_amount = t.ticket_amt + COALESCE(cb.combo_amt, 0),
    r.discount_amount = 0,
    r.total_amount    = t.ticket_amt + COALESCE(cb.combo_amt, 0),
    r.is_paid         = TRUE
WHERE (r.reservation_code LIKE 'CPXR%' OR r.reservation_code LIKE 'CPXFULL%' OR r.reservation_code LIKE 'CPXTODAY%')
  AND r.status = 'CONFIRMED';

-- 8. Insert payments (always linking reservation_id and respecting ck_payment_paid_at)
INSERT IGNORE INTO payment (
    reservation_code, reservation_id, payment_intent_id, txn_ref, gateway_txn_ref,
    amount, method, status, paid_at, created_at
)
SELECT
    x.reservation_code,
    x.id,
    CONCAT('rich-intent-', x.id),
    CONCAT('rich-ref-', x.id),
    CONCAT('rich-txn-', x.id),
    x.total_amount,
    x.pmth,
    x.pst,
    CASE WHEN x.pst IN ('PAID', 'REFUNDED')
         THEN DATE_ADD(x.created_at, INTERVAL 2 MINUTE)
         ELSE NULL END,
    x.created_at
FROM (
    SELECT
        r.id,
        r.reservation_code,
        r.total_amount,
        r.created_at,
        CASE
            WHEN r.reservation_code LIKE 'CPXTODAY%' OR r.reservation_code LIKE 'CPXFULL%' THEN
                CASE WHEN MOD(r.id, 100) < 92 THEN 'PAID' ELSE 'REFUNDED' END
            ELSE
                CASE
                    WHEN MOD(r.id, 100) < 86 THEN 'PAID'
                    WHEN MOD(r.id, 100) < 93 THEN 'REFUNDED'
                    ELSE 'FAILED'
                END
        END AS pst,
        CASE
            WHEN r.channel = 'COUNTER' THEN IF(MOD(r.id, 3) = 0, 'CARD_POS', 'CASH')
            ELSE IF(MOD(r.id, 2) = 0, 'MOMO', 'VNPAY')
        END AS pmth
    FROM reservation r
    WHERE (r.reservation_code LIKE 'CPXR%' OR r.reservation_code LIKE 'CPXFULL%' OR r.reservation_code LIKE 'CPXTODAY%')
      AND r.status = 'CONFIRMED'
      AND NOT EXISTS (SELECT 1 FROM payment p WHERE p.reservation_code = r.reservation_code)
) x;

-- 9. Backfill daily_revenue_rollup for the past 180 days (< CURDATE())
INSERT INTO daily_revenue_rollup (stat_date, theater_id, movie_id, paid_orders, tickets_sold, revenue)
SELECT
    DATE(p.paid_at) AS stat_date,
    rm.theater_id,
    s.movie_id,
    COUNT(DISTINCT r.id) AS paid_orders,
    COALESCE(SUM(tc.ticket_count), 0) AS tickets_sold,
    COALESCE(SUM(p.amount), 0) AS revenue
FROM payment p
JOIN reservation r ON r.id = p.reservation_id
    AND r.status = 'CONFIRMED' AND r.is_deleted = 0
JOIN showtime s ON s.id = r.showtime_id
JOIN room rm ON rm.id = s.room_id
LEFT JOIN (
    SELECT reservation_id, COUNT(*) AS ticket_count
    FROM ticket
    GROUP BY reservation_id
) tc ON tc.reservation_id = r.id
WHERE p.status = 'PAID'
  AND p.paid_at >= DATE_SUB(CURDATE(), INTERVAL 180 DAY)
  AND p.paid_at < CURDATE()
GROUP BY DATE(p.paid_at), rm.theater_id, s.movie_id
ON DUPLICATE KEY UPDATE
    paid_orders = VALUES(paid_orders),
    tickets_sold = VALUES(tickets_sold),
    revenue = VALUES(revenue);

-- 10. Waitlist entries on today's sold-out showtime
INSERT IGNORE INTO showtime_waitlist (showtime_id, user_id, email, seat_count, status)
SELECT @sold_out_showtime_id, u.id, u.email, 2, 'WAITING'
FROM users u
WHERE @sold_out_showtime_id IS NOT NULL
  AND u.username IN ('user1', 'user2', 'user3');

-- 11. Walk-in POS combo orders (today + recent days)
INSERT IGNORE INTO combo_orders (order_code, user_id, sold_channel, status, pay_method, customer_name, total_amount, collected_at, collected_by, created_at)
VALUES
    ('CNT-CMB-TODAY-01', 1, 'COUNTER', 'COLLECTED', 'CASH', 'Counter Guest 1', 158000.00, DATE_SUB(NOW(), INTERVAL 90 MINUTE), 1, DATE_SUB(NOW(), INTERVAL 90 MINUTE)),
    ('CNT-CMB-TODAY-02', 1, 'COUNTER', 'COLLECTED', 'CARD', 'Counter Guest 2', 139000.00, DATE_SUB(NOW(), INTERVAL 60 MINUTE), 1, DATE_SUB(NOW(), INTERVAL 60 MINUTE)),
    ('CNT-CMB-TODAY-03', 1, 'COUNTER', 'COLLECTED', 'TRANSFER', 'Counter Guest 1', 219000.00, DATE_SUB(NOW(), INTERVAL 35 MINUTE), 1, DATE_SUB(NOW(), INTERVAL 35 MINUTE)),
    ('CNT-CMB-TODAY-04', 1, 'COUNTER', 'COLLECTED', 'CASH', 'Counter Guest 3', 70000.00, DATE_SUB(NOW(), INTERVAL 15 MINUTE), 1, DATE_SUB(NOW(), INTERVAL 15 MINUTE)),
    ('CNT-CMB-D1-01', 1, 'COUNTER', 'COLLECTED', 'CASH', 'Walk-in Guest', 139000.00, DATE_SUB(NOW(), INTERVAL 1 DAY), 1, DATE_SUB(NOW(), INTERVAL 1 DAY)),
    ('CNT-CMB-D2-01', 1, 'COUNTER', 'COLLECTED', 'TRANSFER', 'Walk-in Guest', 219000.00, DATE_SUB(NOW(), INTERVAL 2 DAY), 1, DATE_SUB(NOW(), INTERVAL 2 DAY));

INSERT IGNORE INTO combo_order_items (combo_order_id, combo_id, quantity, unit_price, subtotal)
SELECT co.id, 1, 2, 79000.00, 158000.00 FROM combo_orders co WHERE co.order_code = 'CNT-CMB-TODAY-01'
UNION ALL
SELECT co.id, 2, 1, 139000.00, 139000.00 FROM combo_orders co WHERE co.order_code = 'CNT-CMB-TODAY-02'
UNION ALL
SELECT co.id, 3, 1, 219000.00, 219000.00 FROM combo_orders co WHERE co.order_code = 'CNT-CMB-TODAY-03'
UNION ALL
SELECT co.id, 4, 2, 35000.00, 70000.00 FROM combo_orders co WHERE co.order_code = 'CNT-CMB-TODAY-04'
UNION ALL
SELECT co.id, 2, 1, 139000.00, 139000.00 FROM combo_orders co WHERE co.order_code = 'CNT-CMB-D1-01'
UNION ALL
SELECT co.id, 3, 1, 219000.00, 219000.00 FROM combo_orders co WHERE co.order_code = 'CNT-CMB-D2-01';

-- 12. Historical shift reconciliations (last 5 days; today left open for live Cashflow demo)
INSERT IGNORE INTO shift_reconciliation (
    shift_date, shift_label, expected_cash, counted_cash, cash_variance,
    card_amount, transfer_amount, ticket_amount, combo_amount, refund_amount,
    notes, closed_by, closed_at
)
VALUES
    (DATE_SUB(CURDATE(), INTERVAL 5 DAY), 'FULL_DAY', 1450000.00, 1450000.00, 0.00, 620000.00, 380000.00, 2070000.00, 380000.00, 150000.00, 'Balanced end-of-day ledger', 1, TIMESTAMP(DATE_SUB(CURDATE(), INTERVAL 5 DAY), '23:15:00')),
    (DATE_SUB(CURDATE(), INTERVAL 4 DAY), 'FULL_DAY', 1680000.00, 1675000.00, -5000.00, 540000.00, 410000.00, 2210000.00, 420000.00, 0.00, 'Minor coin variance', 1, TIMESTAMP(DATE_SUB(CURDATE(), INTERVAL 4 DAY), '23:10:00')),
    (DATE_SUB(CURDATE(), INTERVAL 3 DAY), 'FULL_DAY', 1920000.00, 1920000.00, 0.00, 890000.00, 520000.00, 2810000.00, 520000.00, 180000.00, 'Busy evening shift', 1, TIMESTAMP(DATE_SUB(CURDATE(), INTERVAL 3 DAY), '23:20:00')),
    (DATE_SUB(CURDATE(), INTERVAL 2 DAY), 'FULL_DAY', 2650000.00, 2650000.00, 0.00, 1120000.00, 740000.00, 3820000.00, 690000.00, 220000.00, 'Peak weekend traffic', 1, TIMESTAMP(DATE_SUB(CURDATE(), INTERVAL 2 DAY), '23:30:00')),
    (DATE_SUB(CURDATE(), INTERVAL 1 DAY), 'FULL_DAY', 2340000.00, 2345000.00, 5000.00, 980000.00, 630000.00, 3360000.00, 590000.00, 160000.00, 'Standard shift cash check', 1, TIMESTAMP(DATE_SUB(CURDATE(), INTERVAL 1 DAY), '23:15:00'));

-- 13. Verified movie reviews across movies 1..10
INSERT IGNORE INTO review (user_id, movie_id, rating, comment, is_active, moderated, created_at)
SELECT u.id, 1, 5, 'Spectacular VFX, punchy IMAX sound, and great pacing from start to finish!', 1, 1, DATE_SUB(NOW(), INTERVAL 3 DAY) FROM users u WHERE u.username = 'user1'
UNION ALL
SELECT u.id, 1, 5, 'This Superman brings real character depth; VIP seats at Thanh Xuan were super comfortable.', 1, 1, DATE_SUB(NOW(), INTERVAL 2 DAY) FROM users u WHERE u.username = 'user2'
UNION ALL
SELECT u.id, 1, 4, 'Thrilling action; the opening act is a bit measured, but the climax really delivers.', 1, 1, DATE_SUB(NOW(), INTERVAL 1 DAY) FROM users u WHERE u.username = 'user3'
UNION ALL
SELECT u.id, 2, 5, 'Toothless is adorable—the whole family loved watching this over the weekend.', 1, 1, DATE_SUB(NOW(), INTERVAL 4 DAY) FROM users u WHERE u.username = 'user1'
UNION ALL
SELECT u.id, 2, 4, 'Gorgeous animation and a soaring orchestral score.', 1, 1, DATE_SUB(NOW(), INTERVAL 2 DAY) FROM users u WHERE u.username = 'user4'
UNION ALL
SELECT u.id, 3, 5, 'Jack Sparrow is as charming as ever—pure swashbuckling entertainment.', 1, 1, DATE_SUB(NOW(), INTERVAL 5 DAY) FROM users u WHERE u.username = 'user2'
UNION ALL
SELECT u.id, 4, 5, 'Timeless script and sharp dialogue; well worth rewatching on the big screen.', 1, 1, DATE_SUB(NOW(), INTERVAL 6 DAY) FROM users u WHERE u.username = 'user3'
UNION ALL
SELECT u.id, 5, 5, 'Unforgettable final battle—easily one of the best superhero films of the decade!', 1, 1, DATE_SUB(NOW(), INTERVAL 3 DAY) FROM users u WHERE u.username = 'user1'
UNION ALL
SELECT u.id, 5, 5, 'Third rewatch and the portals scene still gives me chills.', 1, 1, DATE_SUB(NOW(), INTERVAL 1 DAY) FROM users u WHERE u.username = 'user5'
UNION ALL
SELECT u.id, 6, 5, 'The legendary start of the MCU; Robert Downey Jr nails every scene.', 1, 1, DATE_SUB(NOW(), INTERVAL 2 DAY) FROM users u WHERE u.username = 'user4'
UNION ALL
SELECT u.id, 7, 4, 'Gritty Gotham atmosphere and crystal-clear sound at CinePlex My Dinh.', 1, 1, DATE_SUB(NOW(), INTERVAL 4 DAY) FROM users u WHERE u.username = 'user2'
UNION ALL
SELECT u.id, 8, 5, 'Groundbreaking concept—seeing the bullet-time sequences in theaters is unreal.', 1, 1, DATE_SUB(NOW(), INTERVAL 5 DAY) FROM users u WHERE u.username = 'user5'
UNION ALL
SELECT u.id, 9, 4, 'Relentless choreography and crisp, grounded action.', 1, 1, DATE_SUB(NOW(), INTERVAL 3 DAY) FROM users u WHERE u.username = 'user3'
UNION ALL
SELECT u.id, 10, 5, 'Smart humor that keeps both kids and adults laughing throughout.', 1, 1, DATE_SUB(NOW(), INTERVAL 2 DAY) FROM users u WHERE u.username = 'user1';

-- 14. Loyalty accounts & transactions
INSERT IGNORE INTO loyalty_account (user_id, balance, lifetime_earned)
SELECT u.id,
       CASE u.username
           WHEN 'user1' THEN 1250
           WHEN 'user2' THEN 840
           WHEN 'user3' THEN 620
           WHEN 'user4' THEN 410
           ELSE 320
       END,
       CASE u.username
           WHEN 'user1' THEN 1850
           WHEN 'user2' THEN 1240
           WHEN 'user3' THEN 920
           WHEN 'user4' THEN 610
           ELSE 520
       END
FROM users u
WHERE u.username IN ('user1', 'user2', 'user3', 'user4', 'user5');

INSERT IGNORE INTO loyalty_transaction (user_id, tx_type, points, reference_code, description)
SELECT u.id, 'EARN', 450, CONCAT('SEED-EARN-', u.username, '-1'), 'Earned points from monthly ticket bookings'
FROM users u WHERE u.username IN ('user1', 'user2', 'user3', 'user4', 'user5')
UNION ALL
SELECT u.id, 'REDEEM', -200, CONCAT('SEED-REDEEM-', u.username, '-1'), 'Redeemed 20k discount voucher at counter'
FROM users u WHERE u.username IN ('user1', 'user2', 'user3');

-- 15. User voucher usages & counters
INSERT IGNORE INTO user_voucher (user_id, voucher_id, is_claimed, code, status, claimed_at, used_at, expired_at)
SELECT u.id, v.id, 1, v.code, 'USED', DATE_SUB(NOW(), INTERVAL 10 DAY), DATE_SUB(NOW(), INTERVAL 4 DAY), DATE_ADD(NOW(), INTERVAL 20 DAY)
FROM users u
JOIN vouchers v ON v.code = 'DAWN10'
WHERE u.username IN ('user1', 'user2', 'user3')
UNION ALL
SELECT u.id, v.id, 1, v.code, 'AVAILABLE', DATE_SUB(NOW(), INTERVAL 2 DAY), NULL, DATE_ADD(NOW(), INTERVAL 25 DAY)
FROM users u
JOIN vouchers v ON v.code = 'WEEKEND20'
WHERE u.username IN ('user1', 'user4');

UPDATE vouchers v
SET v.quantity_used = (SELECT COUNT(*) FROM user_voucher uv WHERE uv.voucher_id = v.id AND uv.status = 'USED')
WHERE v.code IN ('DAWN10', 'WEEKEND20', 'SAVE50');

-- 16. Append-only audit logs & cinema anomaly flags
INSERT INTO audit_log (action, entity, entity_id, actor_id, from_state, to_state, status, metadata, created_at)
VALUES
    ('RESERVATION_CREATED', 'RESERVATION', 'CPXTODAY-SEED-01', 1, 'NONE', 'CONFIRMED', 'SUCCESS', '{"channel":"ONLINE","source":"seed"}', DATE_SUB(NOW(), INTERVAL 4 HOUR)),
    ('PAYMENT_PAID', 'PAYMENT', 'rich-txn-seed-01', 1, 'PENDING', 'PAID', 'SUCCESS', '{"method":"MOMO"}', DATE_SUB(NOW(), INTERVAL 3 HOUR)),
    ('COUNTER_SALE', 'RESERVATION', 'CPXTODAY-SEED-02', 1, 'NONE', 'CONFIRMED', 'SUCCESS', '{"method":"CASH","channel":"COUNTER"}', DATE_SUB(NOW(), INTERVAL 2 HOUR)),
    ('TICKET_CHECKED_IN', 'RESERVATION', 'CPXTODAY-SEED-02', 1, 'NOT_CHECKED_IN', 'CHECKED_IN', 'SUCCESS', '{"gate":"Thanh Xuan - Hall 1"}', DATE_SUB(NOW(), INTERVAL 90 MINUTE)),
    ('COMBO_ORDER_COLLECTED', 'COMBO_ORDER', 'CNT-CMB-TODAY-01', 1, 'CONFIRMED', 'COLLECTED', 'SUCCESS', '{"method":"CASH"}', DATE_SUB(NOW(), INTERVAL 90 MINUTE)),
    ('SHIFT_CLOSED', 'SHIFT_RECONCILIATION', 'YESTERDAY', 1, 'OPEN', 'CLOSED', 'SUCCESS', '{"variance":5000}', DATE_SUB(NOW(), INTERVAL 12 HOUR));

INSERT IGNORE INTO cinema_anomaly_flags (flag_type, severity, subject_type, subject_id, score, evidence, status, detected_at)
VALUES
    ('HIGH_REFUND_RATE', 'MEDIUM', 'THEATER', '2', 0.78, 'Weekend refund rate at CinePlex My Dinh rose 6.8% above the 30-day average', 'OPEN', DATE_SUB(NOW(), INTERVAL 6 HOUR)),
    ('PRIME_TIME_SURGE', 'LOW', 'MOVIE', '1', 0.65, 'Evening screenings of Superman exceeded 95% occupancy over the last 48h', 'REVIEWED', DATE_SUB(NOW(), INTERVAL 1 DAY)),
    ('COUNTER_CASH_SPIKE', 'LOW', 'THEATER', '1', 0.59, 'Counter cash transactions at CinePlex Thanh Xuan rose 32% during 19:00-21:00', 'OPEN', DATE_SUB(NOW(), INTERVAL 3 HOUR));
