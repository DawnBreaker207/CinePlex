-- V104__seed_ai_demo.sql: Diverse 90-day customer profiles for K-Means clustering + rich Anomaly Flags
-- Keeps upcoming showtime seats 100% untouched; idempotent & CHECK-constraint safe.

-- 1. Seed 40 demo customers (ai_user_01..40) across 4 behavioral cohorts
INSERT IGNORE INTO users (username, email, password, phone, address, email_verified)
WITH RECURSIVE seq AS (
    SELECT 1 AS n
    UNION ALL
    SELECT n + 1 FROM seq WHERE n < 40
)
SELECT
    CONCAT('ai_user_', LPAD(n, 2, '0')),
    CONCAT('ai_user_', LPAD(n, 2, '0'), '@test.com'),
    '$2a$10$v/AVN94eluHfZaeaOxTRHO/akchqyaVfqEmh2MeRo0.WDRTEsM0iW',
    CONCAT('0981000', LPAD(n, 3, '0')),
    CASE (n MOD 4)
        WHEN 0 THEN 'Hanoi'
        WHEN 1 THEN 'Ho Chi Minh City'
        WHEN 2 THEN 'Da Nang'
        ELSE 'Hai Phong'
    END,
    TRUE
FROM seq;

INSERT IGNORE INTO user_role (user_id, role_id)
SELECT u.id, r.id
FROM users u
JOIN roles r ON r.name = 'USER'
WHERE u.username LIKE 'ai_user_%';

-- 2. Historical 90-day reservations per cohort (no seat_instance mutation, upcoming seats untouched)
--    Cohort 1 (01..10): VIP Weekend High-Spenders (8 bookings, 420k-600k, weekend, no voucher)
--    Cohort 2 (11..20): Frequent Regulars (6 bookings, 200k-260k, mixed days, no voucher)
--    Cohort 3 (21..30): Deal / Voucher Seekers (4 bookings, 140k-190k, mixed, DAWN10/WEEKEND20)
--    Cohort 4 (31..40): Occasional / New (2 bookings, 150k-180k, weekday, no voucher)
INSERT IGNORE INTO reservation (
    reservation_code, user_id, showtime_id, channel, customer_name, customer_phone,
    status, voucher_code, original_amount, discount_amount, total_amount,
    is_paid, is_deleted, created_at
)
WITH RECURSIVE bseq AS (
    SELECT 1 AS k
    UNION ALL
    SELECT k + 1 FROM bseq WHERE k < 8
),
hist_weekend AS (
    SELECT id, show_date, ROW_NUMBER() OVER (ORDER BY show_date DESC, id) AS rn
    FROM showtime
    WHERE show_date BETWEEN DATE_SUB(CURDATE(), INTERVAL 89 DAY) AND DATE_SUB(CURDATE(), INTERVAL 1 DAY)
      AND DAYOFWEEK(show_date) IN (1, 7)
),
hist_weekday AS (
    SELECT id, show_date, ROW_NUMBER() OVER (ORDER BY show_date DESC, id) AS rn
    FROM showtime
    WHERE show_date BETWEEN DATE_SUB(CURDATE(), INTERVAL 89 DAY) AND DATE_SUB(CURDATE(), INTERVAL 1 DAY)
      AND DAYOFWEEK(show_date) NOT IN (1, 7)
)
SELECT
    CONCAT('CPXAI', LPAD(u.id, 4, '0'), 'K', b.k) AS reservation_code,
    u.id AS user_id,
    CASE
        WHEN CAST(SUBSTRING(u.username, 9, 2) AS UNSIGNED) <= 10 THEN hw.id
        WHEN CAST(SUBSTRING(u.username, 9, 2) AS UNSIGNED) <= 20 THEN IF(MOD(b.k, 2) = 0, hw.id, hd.id)
        WHEN CAST(SUBSTRING(u.username, 9, 2) AS UNSIGNED) <= 30 THEN IF(MOD(b.k, 3) = 0, hw.id, hd.id)
        ELSE hd.id
    END AS showtime_id,
    IF(MOD(u.id + b.k, 5) = 0, 'COUNTER', 'ONLINE') AS channel,
    CONCAT('AI Guest ', SUBSTRING(u.username, 9, 2)) AS customer_name,
    u.phone AS customer_phone,
    'CONFIRMED' AS status,
    CASE
        WHEN CAST(SUBSTRING(u.username, 9, 2) AS UNSIGNED) BETWEEN 21 AND 30
            THEN IF(MOD(b.k, 2) = 0, 'WEEKEND20', 'DAWN10')
        ELSE NULL
    END AS voucher_code,
    CASE
        WHEN CAST(SUBSTRING(u.username, 9, 2) AS UNSIGNED) <= 10 THEN 420000 + (u.id MOD 5) * 45000
        WHEN CAST(SUBSTRING(u.username, 9, 2) AS UNSIGNED) <= 20 THEN 200000 + (u.id MOD 4) * 20000
        WHEN CAST(SUBSTRING(u.username, 9, 2) AS UNSIGNED) <= 30 THEN 180000 + (u.id MOD 3) * 15000
        ELSE 155000 + (u.id MOD 3) * 10000
    END AS original_amount,
    CASE
        WHEN CAST(SUBSTRING(u.username, 9, 2) AS UNSIGNED) BETWEEN 21 AND 30 THEN 30000
        ELSE 0
    END AS discount_amount,
    CASE
        WHEN CAST(SUBSTRING(u.username, 9, 2) AS UNSIGNED) <= 10 THEN 420000 + (u.id MOD 5) * 45000
        WHEN CAST(SUBSTRING(u.username, 9, 2) AS UNSIGNED) <= 20 THEN 200000 + (u.id MOD 4) * 20000
        WHEN CAST(SUBSTRING(u.username, 9, 2) AS UNSIGNED) <= 30 THEN 150000 + (u.id MOD 3) * 15000
        ELSE 155000 + (u.id MOD 3) * 10000
    END AS total_amount,
    TRUE AS is_paid,
    FALSE AS is_deleted,
    DATE_SUB(NOW(), INTERVAL (b.k * 8 + (u.id MOD 7)) DAY) AS created_at
FROM users u
JOIN bseq b ON (
    (CAST(SUBSTRING(u.username, 9, 2) AS UNSIGNED) <= 10 AND b.k <= 8)
    OR (CAST(SUBSTRING(u.username, 9, 2) AS UNSIGNED) BETWEEN 11 AND 20 AND b.k <= 6)
    OR (CAST(SUBSTRING(u.username, 9, 2) AS UNSIGNED) BETWEEN 21 AND 30 AND b.k <= 4)
    OR (CAST(SUBSTRING(u.username, 9, 2) AS UNSIGNED) BETWEEN 31 AND 40 AND b.k <= 2)
)
JOIN hist_weekend hw ON hw.rn = 1 + ((u.id + b.k) MOD 20)
JOIN hist_weekday hd ON hd.rn = 1 + ((u.id + b.k) MOD 40)
WHERE u.username LIKE 'ai_user_%';

-- 3. Rich anomaly flags across HIGH / MEDIUM / LOW severities
INSERT INTO cinema_anomaly_flags (flag_type, severity, subject_type, subject_id, score, evidence, status, detected_at)
SELECT * FROM (
    SELECT 'RAPID_SEAT_HOLD' AS flag_type, 'HIGH' AS severity, 'USER' AS subject_type, 'ai_user_24' AS subject_id, 0.94 AS score,
           'Held and released 14 consecutive seats within 12 minutes during Saturday prime time (suspected hold bot)' AS evidence,
           'OPEN' AS status, DATE_SUB(NOW(), INTERVAL 45 MINUTE) AS detected_at
    UNION ALL
    SELECT 'PAYMENT_RETRY_BURST', 'HIGH', 'THEATER', '3', 0.89,
           'MoMo transaction failure rate spiked 18.4% at CinePlex Cau Giay over the last 2 hours',
           'OPEN', DATE_SUB(NOW(), INTERVAL 2 HOUR)
    UNION ALL
    SELECT 'VOUCHER_ABUSE_CLUSTER', 'HIGH', 'VOUCHER', 'WEEKEND20', 0.86,
           'Detected 9 newly registered accounts on the same IP range redeeming WEEKEND20 consecutively',
           'OPEN', DATE_SUB(NOW(), INTERVAL 4 HOUR)
    UNION ALL
    SELECT 'SHOWTIME_LOW_OCCUPANCY', 'MEDIUM', 'SHOWTIME', '18', 0.72,
           '09:00 showtime in Hall 1 Ha Dong reached only 8% occupancy 24h before screening',
           'OPEN', DATE_SUB(NOW(), INTERVAL 5 HOUR)
    UNION ALL
    SELECT 'COMBO_ATTACH_DROP', 'MEDIUM', 'THEATER', '4', 0.68,
           'F&B combo attach rate at Ha Dong box office dropped 22% week-over-week',
           'REVIEWED', DATE_SUB(NOW(), INTERVAL 9 HOUR)
    UNION ALL
    SELECT 'SHIFT_CASH_VARIANCE', 'MEDIUM', 'THEATER', '2', 0.64,
           'Day-shift cash drawer variance of -5,000 VND repeated across the last 2 shifts at My Dinh',
           'RESOLVED', DATE_SUB(NOW(), INTERVAL 1 DAY)
    UNION ALL
    SELECT 'WEEKEND_VIP_SELLOUT', 'LOW', 'MOVIE', '5', 0.54,
           'VIP seats for Avengers: Endgame sold out 48h ahead for Saturday and Sunday evenings',
           'REVIEWED', DATE_SUB(NOW(), INTERVAL 2 DAY)
    UNION ALL
    SELECT 'COUNTER_QUEUE_PEAK', 'LOW', 'THEATER', '1', 0.51,
           'Counter ticket volume at CinePlex Thanh Xuan exceeded 140% of average during 19:00-20:00',
           'RESOLVED', DATE_SUB(NOW(), INTERVAL 3 DAY)
) seed_flags
WHERE NOT EXISTS (
    SELECT 1 FROM cinema_anomaly_flags f
    WHERE f.flag_type = seed_flags.flag_type AND f.subject_id = seed_flags.subject_id
);
