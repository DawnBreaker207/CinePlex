-- V13__privacy_and_notification_prefs.sql: Decree 13/2023 terms acceptance & per-channel notification preferences
ALTER TABLE `users`
  ADD COLUMN `terms_version` varchar(32) DEFAULT NULL,
  ADD COLUMN `terms_accepted_at` datetime DEFAULT NULL;

CREATE TABLE `notification_preferences` (
  `user_id` bigint NOT NULL,
  `marketing_email` tinyint(1) NOT NULL DEFAULT 0,
  `promo_push` tinyint(1) NOT NULL DEFAULT 0,
  `booking_reminder` tinyint(1) NOT NULL DEFAULT 1,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`user_id`),
  CONSTRAINT `fk_notif_prefs_user` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
