-- V3__booking_payment.sql: Reservations, tickets, payments (incl. VietQR & CASH), combos, outbox, and append-only audit_log
SET FOREIGN_KEY_CHECKS = 0;

CREATE TABLE `combos` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `code` varchar(40) COLLATE utf8mb4_unicode_ci NOT NULL,
  `name` varchar(120) COLLATE utf8mb4_unicode_ci NOT NULL,
  `description` varchar(255) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `price` decimal(12,2) NOT NULL,
  `sort_order` int NOT NULL DEFAULT '0',
  `is_active` tinyint(1) NOT NULL DEFAULT '1',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_combos_code` (`code`),
  CONSTRAINT `ck_combos_price_pos` CHECK ((`price` > 0))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE `reservation` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `reservation_code` varchar(20) COLLATE utf8mb4_unicode_ci NOT NULL,
  `idempotency_key` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `user_id` bigint NOT NULL,
  `showtime_id` bigint NOT NULL,
  `channel` varchar(24) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'ONLINE',
  `customer_name` varchar(100) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `customer_phone` varchar(20) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `status` varchar(24) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'PENDING',
  `total_amount` decimal(12,2) NOT NULL DEFAULT '0.00',
  `voucher_code` varchar(50) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `original_amount` decimal(12,2) DEFAULT '0.00',
  `discount_amount` decimal(12,2) DEFAULT '0.00',
  `combo_amount` decimal(12,2) NOT NULL DEFAULT '0.00',
  `expired_at` datetime DEFAULT NULL,
  `is_paid` tinyint(1) DEFAULT '0',
  `is_deleted` tinyint(1) DEFAULT '0',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `version` bigint NOT NULL DEFAULT '0',
  `checked_in` tinyint(1) NOT NULL DEFAULT '0',
  `checked_in_at` datetime DEFAULT NULL,
  `collected_at` datetime DEFAULT NULL,
  `collected_by` bigint DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_reservation_code` (`reservation_code`),
  UNIQUE KEY `ux_reservation_idem` (`idempotency_key`),
  KEY `idx_reservation_user_status_created` (`user_id`,`status`,`created_at`),
  KEY `idx_reservation_status_expired` (`status`,`expired_at`),
  KEY `idx_reservation_showtime_status` (`showtime_id`,`status`),
  KEY `idx_reservation_status_created` (`status`,`created_at`),
  KEY `idx_reservation_deleted_created_id` (`is_deleted`,`created_at`,`id`),
  CONSTRAINT `fk_reservation_showtime` FOREIGN KEY (`showtime_id`) REFERENCES `showtime` (`id`) ON DELETE RESTRICT,
  CONSTRAINT `fk_reservation_user` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`) ON DELETE RESTRICT,
  CONSTRAINT `ck_reservation_paid_status` CHECK ((((`status` = _utf8mb4'CONFIRMED') and (`is_paid` = 1)) or ((`status` <> _utf8mb4'CONFIRMED') and (`is_paid` = 0))))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE `ticket` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `reservation_id` bigint NOT NULL,
  `seat_instance_id` bigint NOT NULL,
  `seat_label` varchar(16) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `ticket_type` enum('NORMAL','VIP','COUPLE','WHEELCHAIR') COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'NORMAL',
  `price` decimal(10,2) NOT NULL,
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_ticket_seat_instance` (`seat_instance_id`),
  KEY `idx_ticket_reservation` (`reservation_id`),
  CONSTRAINT `fk_ticket_reservation` FOREIGN KEY (`reservation_id`) REFERENCES `reservation` (`id`) ON DELETE RESTRICT,
  CONSTRAINT `fk_ticket_seat_instance` FOREIGN KEY (`seat_instance_id`) REFERENCES `seat_instance` (`id`) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE `payment` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `reservation_code` varchar(20) COLLATE utf8mb4_unicode_ci NOT NULL,
  `reservation_id` bigint DEFAULT NULL,
  `payment_intent_id` varchar(255) COLLATE utf8mb4_unicode_ci NOT NULL,
  `txn_ref` varchar(64) COLLATE utf8mb4_unicode_ci NOT NULL,
  `gateway_txn_ref` varchar(255) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `gateway_response` json DEFAULT NULL,
  `amount` decimal(12,2) NOT NULL DEFAULT '0.00',
  `method` varchar(24) COLLATE utf8mb4_unicode_ci NOT NULL,
  `status` varchar(24) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'PENDING',
  `status_reason` varchar(255) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `last_error` text COLLATE utf8mb4_unicode_ci,
  `checked_at` datetime DEFAULT NULL,
  `paid_at` datetime DEFAULT NULL,
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `version` bigint NOT NULL DEFAULT '0',
  `seat_snapshot` text COLLATE utf8mb4_unicode_ci,
  `paid_reservation_code` varchar(20) COLLATE utf8mb4_unicode_ci GENERATED ALWAYS AS (if((`status` = _utf8mb4'PAID'),`reservation_code`,NULL)) STORED,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_payment_txn_ref` (`txn_ref`),
  UNIQUE KEY `uk_payment_txn` (`gateway_txn_ref`),
  UNIQUE KEY `uk_payment_one_paid_per_reservation` (`paid_reservation_code`),
  KEY `idx_payment_reservation_code` (`reservation_code`),
  KEY `idx_payment_reservation_id` (`reservation_id`),
  KEY `idx_payment_intent` (`payment_intent_id`),
  KEY `idx_payment_reservation_created` (`reservation_code`,`created_at`),
  KEY `idx_payment_status_paid_res_amt` (`status`,`paid_at`,`reservation_code`,`amount`),
  CONSTRAINT `ck_payment_paid_at` CHECK ((((`status` in (_utf8mb4'PENDING',_utf8mb4'FAILED',_utf8mb4'CANCELED')) and (`paid_at` is null)) or (`status` not in (_utf8mb4'PENDING',_utf8mb4'FAILED',_utf8mb4'CANCELED'))))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE `reservation_combos` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `reservation_id` bigint NOT NULL,
  `combo_id` bigint NOT NULL,
  `quantity` int NOT NULL,
  `unit_price` decimal(12,2) NOT NULL,
  `subtotal` decimal(12,2) NOT NULL,
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_reservation_combos` (`reservation_id`,`combo_id`),
  KEY `fk_res_combo_combo` (`combo_id`),
  CONSTRAINT `fk_res_combo_combo` FOREIGN KEY (`combo_id`) REFERENCES `combos` (`id`) ON DELETE RESTRICT,
  CONSTRAINT `fk_res_combo_reservation` FOREIGN KEY (`reservation_id`) REFERENCES `reservation` (`id`) ON DELETE RESTRICT,
  CONSTRAINT `ck_reservation_combos_price` CHECK (((`unit_price` > 0) and (`subtotal` = (`unit_price` * `quantity`)))),
  CONSTRAINT `ck_reservation_combos_qty` CHECK (((`quantity` >= 1) and (`quantity` <= 20)))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE `combo_orders` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `order_code` varchar(32) COLLATE utf8mb4_unicode_ci NOT NULL,
  `reservation_id` bigint DEFAULT NULL,
  `user_id` bigint DEFAULT NULL,
  `sold_channel` enum('ONLINE','COUNTER') COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'COUNTER',
  `status` enum('CONFIRMED','COLLECTED') COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'CONFIRMED',
  `pay_method` varchar(20) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `customer_name` varchar(120) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `total_amount` decimal(12,2) NOT NULL,
  `collected_at` datetime DEFAULT NULL,
  `collected_by` bigint DEFAULT NULL,
  `version` bigint NOT NULL DEFAULT '0',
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

CREATE TABLE `outbox` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `event_type` varchar(50) COLLATE utf8mb4_unicode_ci NOT NULL,
  `aggregate_type` varchar(30) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'payment',
  `exchange` varchar(100) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'payment.exchange',
  `routing_key` varchar(100) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'payment.completed',
  `aggregate_id` varchar(50) COLLATE utf8mb4_unicode_ci NOT NULL,
  `payload` text COLLATE utf8mb4_unicode_ci,
  `status` varchar(20) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'PENDING',
  `attempts` int NOT NULL DEFAULT '0',
  `last_error` text COLLATE utf8mb4_unicode_ci,
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `version` bigint NOT NULL DEFAULT '0',
  `retry_cycle` int NOT NULL DEFAULT '0',
  PRIMARY KEY (`id`),
  UNIQUE KEY `ux_outbox_event_aggregate` (`event_type`,`aggregate_id`),
  KEY `idx_outbox_status` (`status`),
  KEY `idx_outbox_aggregate` (`aggregate_id`),
  KEY `idx_outbox_status_updated` (`status`,`updated_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE `processed_events` (
  `event_id` varchar(64) COLLATE utf8mb4_unicode_ci NOT NULL,
  `processed_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`event_id`),
  KEY `idx_processed_events_at` (`processed_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE `audit_log` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `action` varchar(64) COLLATE utf8mb4_unicode_ci NOT NULL,
  `entity` varchar(64) COLLATE utf8mb4_unicode_ci NOT NULL,
  `entity_id` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `actor_id` bigint DEFAULT NULL,
  `from_state` varchar(32) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `to_state` varchar(32) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `metadata` varchar(4096) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `status` varchar(20) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'SUCCESS',
  `ip_address` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `old_value` text COLLATE utf8mb4_unicode_ci,
  `new_value` text COLLATE utf8mb4_unicode_ci,
  `prev_hash` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `entry_hash` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  PRIMARY KEY (`id`,`created_at`),
  KEY `idx_audit_entity` (`entity`,`entity_id`),
  KEY `idx_audit_action_created` (`action`,`created_at`),
  KEY `idx_audit_actor_id` (`actor_id`,`created_at`),
  KEY `idx_audit_log_entry_hash` (`entry_hash`),
  KEY `idx_audit_created_id` (`created_at`,`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

DROP TRIGGER IF EXISTS trg_audit_log_no_update;
DROP TRIGGER IF EXISTS trg_audit_log_no_delete;
CREATE TRIGGER trg_audit_log_no_update
BEFORE UPDATE ON audit_log
FOR EACH ROW
SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'audit_log is append-only';
CREATE TRIGGER trg_audit_log_no_delete
BEFORE DELETE ON audit_log
FOR EACH ROW
SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'audit_log is append-only';

SET FOREIGN_KEY_CHECKS = 1;
