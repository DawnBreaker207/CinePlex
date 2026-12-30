-- V4__ai_analytics.sql: Classical ML anomaly flags & daily revenue rollup
CREATE TABLE `cinema_anomaly_flags` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `flag_type` varchar(64) COLLATE utf8mb4_unicode_ci NOT NULL,
  `severity` varchar(16) COLLATE utf8mb4_unicode_ci NOT NULL,
  `subject_type` varchar(32) COLLATE utf8mb4_unicode_ci NOT NULL,
  `subject_id` varchar(64) COLLATE utf8mb4_unicode_ci NOT NULL,
  `score` double NOT NULL,
  `evidence` text COLLATE utf8mb4_unicode_ci,
  `status` varchar(20) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'OPEN',
  `detected_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_anomaly_status_detected` (`status`,`detected_at`),
  KEY `idx_anomaly_subject` (`subject_type`,`subject_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE `daily_revenue_rollup` (
  `stat_date` date NOT NULL,
  `theater_id` bigint NOT NULL,
  `movie_id` bigint NOT NULL,
  `paid_orders` int NOT NULL DEFAULT '0',
  `tickets_sold` int NOT NULL DEFAULT '0',
  `revenue` decimal(14,2) NOT NULL DEFAULT '0.00',
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`stat_date`,`theater_id`,`movie_id`),
  KEY `idx_rollup_theater_date` (`theater_id`,`stat_date`),
  KEY `idx_rollup_movie_date` (`movie_id`,`stat_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
