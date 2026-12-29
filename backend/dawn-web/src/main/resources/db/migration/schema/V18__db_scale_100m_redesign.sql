-- V18__db_scale_100m_redesign.sql
-- Comprehensive 10M-100M DB design hardening (see docs/architecture/db-scale-redesign-100m.md):
--  1. Drop redundant / ultra-low-cardinality indexes left over from V5/V6.
--  2. Align money precision to DECIMAL(12,2) across reservation & payment (matches combo_orders).
--  3. Replace rigid MySQL ENUMs with VARCHAR(24) on hot growing tables (preserves CHECK constraints).
--  4. Standardize TIMESTAMP -> DATETIME (eliminates Y2038 limit).
--  5. Add snapshot/join/partition columns: ticket.seat_label, payment.reservation_id, seat_instance.show_date + backfill.
--  6. Harden seat_instance FKs from ON DELETE CASCADE -> ON DELETE RESTRICT.
--  7. Upgrade audit_log PRIMARY KEY to (id, created_at) so monthly RANGE COLUMNS partitioning is unblocked.

-- 1. Drop redundant leftmost-prefix & low-cardinality indexes
DROP INDEX `idx_reservation_status` ON `reservation`;
DROP INDEX `idx_reservation_user_id` ON `reservation`;
DROP INDEX `idx_payment_status` ON `payment`;
DROP INDEX `idx_audit_created` ON `audit_log`;
DROP INDEX `idx_audit_status` ON `audit_log`;

-- 2. Align money precision to DECIMAL(12,2)
ALTER TABLE `reservation`
  MODIFY COLUMN `total_amount` decimal(12,2) NOT NULL DEFAULT '0.00',
  MODIFY COLUMN `original_amount` decimal(12,2) DEFAULT '0.00',
  MODIFY COLUMN `discount_amount` decimal(12,2) DEFAULT '0.00';

ALTER TABLE `payment`
  MODIFY COLUMN `amount` decimal(12,2) NOT NULL DEFAULT '0.00';

-- 3. Replace ENUM with VARCHAR(24) on high-volume tables (zero future metadata-lock enum rebuilds)
-- Drop generated column + dependent unique index temporarily while modifying payment.status
ALTER TABLE `payment`
  DROP INDEX `uk_payment_one_paid_per_reservation`,
  DROP COLUMN `paid_reservation_code`,
  DROP CHECK `ck_payment_paid_at`;

ALTER TABLE `payment`
  MODIFY COLUMN `method` varchar(24) COLLATE utf8mb4_unicode_ci NOT NULL,
  MODIFY COLUMN `status` varchar(24) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'PENDING',
  ADD COLUMN `paid_reservation_code` varchar(20) COLLATE utf8mb4_unicode_ci
    GENERATED ALWAYS AS (if((`status` = 'PAID'), `reservation_code`, NULL)) STORED,
  ADD UNIQUE KEY `uk_payment_one_paid_per_reservation` (`paid_reservation_code`),
  ADD CONSTRAINT `ck_payment_paid_at`
    CHECK (((`status` IN ('PENDING', 'FAILED', 'CANCELED')) AND (`paid_at` IS NULL))
      OR (`status` NOT IN ('PENDING', 'FAILED', 'CANCELED')));

ALTER TABLE `reservation`
  DROP CHECK `ck_reservation_paid_status`;

ALTER TABLE `reservation`
  MODIFY COLUMN `channel` varchar(24) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'ONLINE',
  MODIFY COLUMN `status` varchar(24) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'PENDING',
  ADD CONSTRAINT `ck_reservation_paid_status`
    CHECK (((`status` = 'CONFIRMED') AND (`is_paid` = 1))
      OR ((`status` <> 'CONFIRMED') AND (`is_paid` = 0)));

ALTER TABLE `seat_instance`
  MODIFY COLUMN `status` varchar(24) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'AVAILABLE';

-- 4. Standardize TIMESTAMP -> DATETIME (avoid 2038 limit & session TZ drift)
ALTER TABLE `combos`
  MODIFY COLUMN `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  MODIFY COLUMN `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP;

ALTER TABLE `reservation_combos`
  MODIFY COLUMN `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  MODIFY COLUMN `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP;

ALTER TABLE `processed_events`
  MODIFY COLUMN `processed_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP;

-- 5. Snapshot, BIGINT join & partition prep columns + backfill
ALTER TABLE `ticket`
  ADD COLUMN `seat_label` varchar(16) COLLATE utf8mb4_unicode_ci DEFAULT NULL AFTER `seat_instance_id`;

UPDATE `ticket` t
JOIN `seat_instance` si ON si.id = t.seat_instance_id
JOIN `seat_template` st ON st.id = si.seat_template_id
SET t.seat_label = CONCAT(st.row_label, st.seat_number)
WHERE t.seat_label IS NULL;

ALTER TABLE `payment`
  ADD COLUMN `reservation_id` bigint DEFAULT NULL AFTER `reservation_code`,
  ADD KEY `idx_payment_reservation_id` (`reservation_id`);

UPDATE `payment` p
JOIN `reservation` r ON r.reservation_code = p.reservation_code
SET p.reservation_id = r.id
WHERE p.reservation_id IS NULL;

ALTER TABLE `seat_instance`
  ADD COLUMN `show_date` date DEFAULT NULL AFTER `showtime_id`,
  ADD KEY `idx_seat_instance_show_date` (`show_date`);

UPDATE `seat_instance` si
JOIN `showtime` s ON s.id = si.showtime_id
SET si.show_date = s.show_date
WHERE si.show_date IS NULL;

-- 6. Protect seat_instance from accidental cascading deletes on template/showtime
ALTER TABLE `seat_instance`
  DROP FOREIGN KEY `fk_seat_instance_showtime`,
  DROP FOREIGN KEY `fk_seat_instance_template`;

ALTER TABLE `seat_instance`
  ADD CONSTRAINT `fk_seat_instance_showtime`
    FOREIGN KEY (`showtime_id`) REFERENCES `showtime` (`id`) ON DELETE RESTRICT,
  ADD CONSTRAINT `fk_seat_instance_template`
    FOREIGN KEY (`seat_template_id`) REFERENCES `seat_template` (`id`) ON DELETE RESTRICT;

-- 7. Upgrade audit_log PK to (id, created_at) so monthly RANGE COLUMNS partitioning is unblocked
ALTER TABLE `audit_log`
  DROP PRIMARY KEY,
  ADD PRIMARY KEY (`id`, `created_at`);
