-- V7__ai_ml.sql: Classical ML cinema anomaly flags
SET FOREIGN_KEY_CHECKS = 0;

CREATE TABLE `cinema_anomaly_flags` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `flag_type` varchar(64) NOT NULL,
  `severity` varchar(16) NOT NULL,
  `subject_type` varchar(32) NOT NULL,
  `subject_id` varchar(64) NOT NULL,
  `score` double NOT NULL,
  `evidence` text,
  `status` varchar(20) NOT NULL DEFAULT 'OPEN',
  `detected_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_anomaly_status_detected` (`status`,`detected_at`),
  KEY `idx_anomaly_subject` (`subject_type`,`subject_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

SET FOREIGN_KEY_CHECKS = 1;
