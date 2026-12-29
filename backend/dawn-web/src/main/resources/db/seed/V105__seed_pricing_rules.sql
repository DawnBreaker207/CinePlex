-- V105__seed_pricing_rules.sql: Realistic dynamic pricing rules + sync upcoming AVAILABLE seats
INSERT INTO pricing_rules (name, day_of_week, start_time, end_time, specific_date, adjust_kind, adjust_value, priority, active)
SELECT * FROM (
    SELECT 'Happy Tuesday (-15%)' AS name, 2 AS day_of_week, NULL AS start_time, NULL AS end_time, NULL AS specific_date,
           'PERCENT' AS adjust_kind, -15.00 AS adjust_value, 10 AS priority, TRUE AS active
    UNION ALL
    SELECT 'Saturday Surcharge (+15,000 VND)', 6, NULL, NULL, NULL, 'FIXED', 15000.00, 20, TRUE
    UNION ALL
    SELECT 'Sunday Surcharge (+15,000 VND)', 7, NULL, NULL, NULL, 'FIXED', 15000.00, 20, TRUE
    UNION ALL
    SELECT 'Prime Time 18:00-22:00 (+10,000 VND)', NULL, '18:00:00', '22:00:00', NULL, 'FIXED', 10000.00, 30, TRUE
) seed_rules
WHERE NOT EXISTS (
    SELECT 1 FROM pricing_rules pr WHERE pr.name = seed_rules.name
);
