-- V17__scale_10m_100m_indexes_and_rollup.sql
-- High-scale (1M-100M rows) covering indexes + daily revenue rollup table
-- backed by disposable 3M-row MySQL 8.4.5 EXPLAIN ANALYZE benchmark (2026-12-29).

CREATE INDEX `idx_payment_status_paid_res_amt`
  ON `payment` (`status`, `paid_at`, `reservation_code`, `amount`);

CREATE INDEX `idx_audit_created_id`
  ON `audit_log` (`created_at`, `id`);

CREATE INDEX `idx_reservation_deleted_created_id`
  ON `reservation` (`is_deleted`, `created_at`, `id`);

CREATE TABLE `daily_revenue_rollup` (
  `stat_date` date NOT NULL,
  `theater_id` bigint NOT NULL,
  `movie_id` bigint NOT NULL,
  `paid_orders` int NOT NULL DEFAULT '0',
  `tickets_sold` int NOT NULL DEFAULT '0',
  `revenue` decimal(14,2) NOT NULL DEFAULT '0.00',
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`stat_date`, `theater_id`, `movie_id`),
  KEY `idx_rollup_theater_date` (`theater_id`, `stat_date`),
  KEY `idx_rollup_movie_date` (`movie_id`, `stat_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
