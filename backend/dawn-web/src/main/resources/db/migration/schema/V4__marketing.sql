-- V4__marketing.sql: Vouchers (with ARCHIVED & public redemption tracking) and user vouchers
SET FOREIGN_KEY_CHECKS = 0;

CREATE TABLE `vouchers` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `name` varchar(255) COLLATE utf8mb4_unicode_ci NOT NULL,
  `code` varchar(50) COLLATE utf8mb4_unicode_ci NOT NULL,
  `start_at` datetime NOT NULL,
  `end_at` datetime NOT NULL,
  `quantity_total` int NOT NULL DEFAULT '0',
  `quantity_used` int NOT NULL DEFAULT '0',
  `min_order_value` decimal(10,2) NOT NULL DEFAULT '0.00',
  `discount_type` enum('FIXED','PERCENT') COLLATE utf8mb4_unicode_ci NOT NULL,
  `discount_value` decimal(10,2) NOT NULL,
  `max_discount_amount` decimal(10,2) DEFAULT NULL,
  `conditions` json DEFAULT NULL,
  `category` enum('CAMPAIGN','SYSTEM') COLLATE utf8mb4_unicode_ci DEFAULT 'CAMPAIGN',
  `group_ref` varchar(50) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `status` enum('SCHEDULED','ACTIVE','PAUSED','EXPIRED','EXHAUSTED','PENDING_APPROVAL','ARCHIVED') COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'SCHEDULED',
  `max_per_user` int NOT NULL DEFAULT '1',
  `version` bigint NOT NULL DEFAULT '0',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `created_by_admin_id` bigint DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `code` (`code`),
  KEY `idx_voucher_validity` (`code`,`start_at`,`end_at`),
  KEY `idx_voucher_status` (`status`),
  KEY `fk_voucher_creator` (`created_by_admin_id`),
  CONSTRAINT `fk_voucher_creator` FOREIGN KEY (`created_by_admin_id`) REFERENCES `users` (`id`) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE `user_voucher` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `user_id` bigint NOT NULL,
  `voucher_id` bigint NOT NULL,
  `is_claimed` tinyint(1) NOT NULL DEFAULT '1',
  `code` varchar(50) COLLATE utf8mb4_unicode_ci NOT NULL,
  `status` enum('AVAILABLE','USED','EXPIRED') COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'AVAILABLE',
  `claimed_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `used_at` datetime DEFAULT NULL,
  `reservation_code` varchar(20) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `expired_at` datetime NOT NULL,
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime DEFAULT NULL ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `fk_uv_voucher` (`voucher_id`),
  KEY `idx_uv_user` (`user_id`),
  KEY `idx_uv_status` (`status`),
  KEY `idx_uv_reservation_code` (`reservation_code`),
  CONSTRAINT `fk_uv_user` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`) ON DELETE CASCADE,
  CONSTRAINT `fk_uv_voucher` FOREIGN KEY (`voucher_id`) REFERENCES `vouchers` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

SET FOREIGN_KEY_CHECKS = 1;
