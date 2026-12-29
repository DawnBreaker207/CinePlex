-- V10__combo_orders_and_collect.sql: Standalone combo orders (counter sale & pickup queue) + paper ticket collect tracking
CREATE TABLE `combo_orders` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `order_code` varchar(32) NOT NULL,
  `reservation_id` bigint DEFAULT NULL,
  `user_id` bigint DEFAULT NULL,
  `sold_channel` enum('ONLINE','COUNTER') NOT NULL DEFAULT 'COUNTER',
  `status` enum('CONFIRMED','COLLECTED') NOT NULL DEFAULT 'CONFIRMED',
  `pay_method` varchar(20) DEFAULT NULL,
  `customer_name` varchar(120) DEFAULT NULL,
  `total_amount` decimal(12,2) NOT NULL,
  `collected_at` datetime DEFAULT NULL,
  `collected_by` bigint DEFAULT NULL,
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_combo_orders_code` (`order_code`),
  KEY `idx_combo_orders_status_created` (`status`,`created_at`),
  KEY `fk_combo_orders_reservation` (`reservation_id`),
  CONSTRAINT `fk_combo_orders_reservation` FOREIGN KEY (`reservation_id`) REFERENCES `reservation` (`id`) ON DELETE RESTRICT,
  CONSTRAINT `ck_combo_orders_total_pos` CHECK ((`total_amount` > 0))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE `combo_order_items` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `combo_order_id` bigint NOT NULL,
  `combo_id` bigint NOT NULL,
  `quantity` int NOT NULL,
  `unit_price` decimal(12,2) NOT NULL,
  `subtotal` decimal(12,2) NOT NULL,
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_combo_order_items` (`combo_order_id`,`combo_id`),
  KEY `fk_combo_order_items_combo` (`combo_id`),
  CONSTRAINT `fk_combo_order_items_order` FOREIGN KEY (`combo_order_id`) REFERENCES `combo_orders` (`id`) ON DELETE RESTRICT,
  CONSTRAINT `fk_combo_order_items_combo` FOREIGN KEY (`combo_id`) REFERENCES `combos` (`id`) ON DELETE RESTRICT,
  CONSTRAINT `ck_combo_order_items_qty` CHECK (((`quantity` >= 1) and (`quantity` <= 20))),
  CONSTRAINT `ck_combo_order_items_price` CHECK (((`unit_price` > 0) and (`subtotal` = (`unit_price` * `quantity`))))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

ALTER TABLE `reservation`
  ADD COLUMN `collected_at` datetime DEFAULT NULL,
  ADD COLUMN `collected_by` bigint DEFAULT NULL;
