-- V12__campaigns_and_dynamic_pricing.sql: Holiday campaigns & dynamic seat pricing rules
CREATE TABLE `campaigns` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `name` varchar(255) NOT NULL,
  `description` text,
  `starts_at` datetime NOT NULL,
  `ends_at` datetime NOT NULL,
  `active` tinyint(1) NOT NULL DEFAULT 0,
  `per_user_limit` int NOT NULL DEFAULT 1,
  `version` bigint NOT NULL DEFAULT 0,
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_campaigns_active_window` (`active`,`starts_at`,`ends_at`),
  CONSTRAINT `ck_campaigns_window` CHECK ((`ends_at` > `starts_at`)),
  CONSTRAINT `ck_campaigns_per_user_pos` CHECK ((`per_user_limit` >= 1))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

ALTER TABLE `vouchers`
  ADD COLUMN `campaign_id` bigint DEFAULT NULL,
  ADD KEY `fk_vouchers_campaign` (`campaign_id`),
  ADD CONSTRAINT `fk_vouchers_campaign` FOREIGN KEY (`campaign_id`) REFERENCES `campaigns` (`id`) ON DELETE SET NULL;

CREATE TABLE `campaign_articles` (
  `campaign_id` bigint NOT NULL,
  `article_id` bigint NOT NULL,
  PRIMARY KEY (`campaign_id`,`article_id`),
  KEY `fk_campaign_articles_article` (`article_id`),
  CONSTRAINT `fk_campaign_articles_campaign` FOREIGN KEY (`campaign_id`) REFERENCES `campaigns` (`id`) ON DELETE CASCADE,
  CONSTRAINT `fk_campaign_articles_article` FOREIGN KEY (`article_id`) REFERENCES `article` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE `seat_base_prices` (
  `seat_type` varchar(32) NOT NULL,
  `price` decimal(12,2) NOT NULL,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`seat_type`),
  CONSTRAINT `ck_seat_base_prices_pos` CHECK ((`price` > 0))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

INSERT IGNORE INTO `seat_base_prices` (`seat_type`, `price`) VALUES
  ('NORMAL', 75000.00),
  ('VIP', 110000.00),
  ('COUPLE', 180000.00),
  ('WHEELCHAIR', 75000.00);

CREATE TABLE `pricing_rules` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `name` varchar(255) NOT NULL,
  `day_of_week` tinyint DEFAULT NULL,
  `start_time` time DEFAULT NULL,
  `end_time` time DEFAULT NULL,
  `specific_date` date DEFAULT NULL,
  `adjust_kind` enum('PERCENT','FIXED') NOT NULL,
  `adjust_value` decimal(12,2) NOT NULL,
  `priority` int NOT NULL DEFAULT 100,
  `active` tinyint(1) NOT NULL DEFAULT 1,
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_pricing_rules_active_prio` (`active`,`priority`),
  CONSTRAINT `ck_pricing_rules_dow` CHECK ((`day_of_week` IS NULL OR (`day_of_week` >= 1 AND `day_of_week` <= 7)))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
