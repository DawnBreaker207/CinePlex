-- V5__operations_and_seed.sql: Shift cashflow reconciliation (BL-13), loyalty (BL-08), waitlist (BL-11) & reference seeds
SET FOREIGN_KEY_CHECKS = 0;

CREATE TABLE `shift_reconciliation` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `shift_date` date NOT NULL,
  `shift_label` varchar(20) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'FULL_DAY',
  `expected_cash` decimal(14,2) NOT NULL DEFAULT '0.00',
  `counted_cash` decimal(14,2) NOT NULL DEFAULT '0.00',
  `cash_variance` decimal(14,2) NOT NULL DEFAULT '0.00',
  `card_amount` decimal(14,2) NOT NULL DEFAULT '0.00',
  `transfer_amount` decimal(14,2) NOT NULL DEFAULT '0.00',
  `ticket_amount` decimal(14,2) NOT NULL DEFAULT '0.00',
  `combo_amount` decimal(14,2) NOT NULL DEFAULT '0.00',
  `refund_amount` decimal(14,2) NOT NULL DEFAULT '0.00',
  `notes` varchar(500) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `closed_by` bigint NOT NULL,
  `closed_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_shift_date_label` (`shift_date`,`shift_label`),
  KEY `idx_shift_closed_at` (`closed_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE `loyalty_account` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `user_id` bigint NOT NULL,
  `balance` int NOT NULL DEFAULT '0',
  `lifetime_earned` int NOT NULL DEFAULT '0',
  `version` bigint DEFAULT '0',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_loyalty_account_user` (`user_id`),
  CONSTRAINT `fk_loyalty_account_user` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`) ON DELETE CASCADE,
  CONSTRAINT `ck_loyalty_balance_non_neg` CHECK ((`balance` >= 0))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE `loyalty_transaction` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `user_id` bigint NOT NULL,
  `tx_type` varchar(20) COLLATE utf8mb4_unicode_ci NOT NULL,
  `points` int NOT NULL,
  `reference_code` varchar(64) COLLATE utf8mb4_unicode_ci NOT NULL,
  `description` varchar(255) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_loyalty_tx_type_ref` (`tx_type`,`reference_code`),
  KEY `idx_loyalty_tx_user_created` (`user_id`,`created_at`),
  CONSTRAINT `fk_loyalty_tx_user` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE `showtime_waitlist` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `showtime_id` bigint NOT NULL,
  `user_id` bigint NOT NULL,
  `email` varchar(255) COLLATE utf8mb4_unicode_ci NOT NULL,
  `seat_count` int NOT NULL DEFAULT '1',
  `status` varchar(20) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'WAITING',
  `notified_at` datetime DEFAULT NULL,
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_waitlist_showtime_user` (`showtime_id`,`user_id`),
  KEY `idx_waitlist_showtime_status` (`showtime_id`,`status`),
  CONSTRAINT `fk_waitlist_showtime` FOREIGN KEY (`showtime_id`) REFERENCES `showtime` (`id`) ON DELETE CASCADE,
  CONSTRAINT `fk_waitlist_user` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Reference seed data
INSERT IGNORE INTO roles (name) VALUES
    ('OWNER'),
    ('USER'),
    ('STAFF'),
    ('MANAGER'),
    ('ADMIN');

INSERT IGNORE INTO genre (name) VALUES
    ('Sci-Fi'),
    ('Adventure'),
    ('Action'),
    ('Fantasy'),
    ('Family'),
    ('Thriller'),
    ('Crime'),
    ('Drama'),
    ('Comedy'),
    ('Animation');

INSERT IGNORE INTO theater (name, location) VALUES
    ('CinePlex Thanh Xuan', 'Royal City Urban Area, Thanh Xuan, Hanoi'),
    ('CinePlex My Dinh', 'My Dinh Urban Area, Nam Tu Liem, Hanoi'),
    ('CinePlex Cau Giay', '236 Cau Giay, Hanoi'),
    ('CinePlex Ha Dong', 'Ha Dong, Hanoi'),
    ('CinePlex Dai Mo', 'Dai Mo, Hanoi');

INSERT IGNORE INTO room (theater_id, name, total_seats) VALUES
    (1, 'Hall 1', 60),
    (1, 'Hall 2', 40),
    (2, 'Hall 1', 60),
    (2, 'Hall 2', 50),
    (3, 'Hall 1', 80),
    (3, 'Hall 2', 60),
    (4, 'Hall 1', 60),
    (5, 'Hall 1', 60);

INSERT IGNORE INTO seat_template (room_id, row_label, seat_number, seat_type, pos_x, pos_y) VALUES
    (1, 'A', 1, 'NORMAL', 0, 0), (1, 'A', 2, 'NORMAL', 1, 0), (1, 'A', 3, 'NORMAL', 2, 0), (1, 'A', 4, 'NORMAL', 3, 0), (1, 'A', 5, 'NORMAL', 4, 0),
    (1, 'A', 6, 'NORMAL', 5, 0), (1, 'A', 7, 'NORMAL', 6, 0), (1, 'A', 8, 'NORMAL', 7, 0), (1, 'A', 9, 'NORMAL', 8, 0), (1, 'A', 10, 'NORMAL', 9, 0),
    (1, 'B', 1, 'NORMAL', 0, 1), (1, 'B', 2, 'NORMAL', 1, 1), (1, 'B', 3, 'NORMAL', 2, 1), (1, 'B', 4, 'NORMAL', 3, 1), (1, 'B', 5, 'NORMAL', 4, 1),
    (1, 'B', 6, 'NORMAL', 5, 1), (1, 'B', 7, 'NORMAL', 6, 1), (1, 'B', 8, 'NORMAL', 7, 1), (1, 'B', 9, 'NORMAL', 8, 1), (1, 'B', 10, 'NORMAL', 9, 1),
    (1, 'C', 1, 'NORMAL', 0, 2), (1, 'C', 2, 'NORMAL', 1, 2), (1, 'C', 3, 'NORMAL', 2, 2), (1, 'C', 4, 'NORMAL', 3, 2), (1, 'C', 5, 'NORMAL', 4, 2),
    (1, 'C', 6, 'NORMAL', 5, 2), (1, 'C', 7, 'NORMAL', 6, 2), (1, 'C', 8, 'NORMAL', 7, 2), (1, 'C', 9, 'NORMAL', 8, 2), (1, 'C', 10, 'NORMAL', 9, 2),
    (1, 'D', 1, 'VIP', 0, 3), (1, 'D', 2, 'VIP', 1, 3), (1, 'D', 3, 'VIP', 2, 3), (1, 'D', 4, 'VIP', 3, 3), (1, 'D', 5, 'VIP', 4, 3),
    (1, 'D', 6, 'VIP', 5, 3), (1, 'D', 7, 'VIP', 6, 3), (1, 'D', 8, 'VIP', 7, 3), (1, 'D', 9, 'VIP', 8, 3), (1, 'D', 10, 'VIP', 9, 3),
    (1, 'E', 1, 'VIP', 0, 4), (1, 'E', 2, 'VIP', 1, 4), (1, 'E', 3, 'VIP', 2, 4), (1, 'E', 4, 'VIP', 3, 4), (1, 'E', 5, 'VIP', 4, 4),
    (1, 'E', 6, 'VIP', 5, 4), (1, 'E', 7, 'VIP', 6, 4), (1, 'E', 8, 'VIP', 7, 4), (1, 'E', 9, 'VIP', 8, 4), (1, 'E', 10, 'VIP', 9, 4);

INSERT IGNORE INTO seat_template (room_id, row_label, seat_number, seat_type, pos_x, pos_y) SELECT 2, st.row_label, st.seat_number, st.seat_type, st.pos_x, st.pos_y FROM seat_template st WHERE st.room_id = 1 LIMIT 40;
INSERT IGNORE INTO seat_template (room_id, row_label, seat_number, seat_type, pos_x, pos_y) SELECT 3, st.row_label, st.seat_number, st.seat_type, st.pos_x, st.pos_y FROM seat_template st WHERE st.room_id = 1 LIMIT 60;
INSERT IGNORE INTO seat_template (room_id, row_label, seat_number, seat_type, pos_x, pos_y) SELECT 4, st.row_label, st.seat_number, st.seat_type, st.pos_x, st.pos_y FROM seat_template st WHERE st.room_id = 1 LIMIT 50;
INSERT IGNORE INTO seat_template (room_id, row_label, seat_number, seat_type, pos_x, pos_y) SELECT 5, st.row_label, st.seat_number, st.seat_type, st.pos_x, st.pos_y FROM seat_template st WHERE st.room_id = 1 LIMIT 80;
INSERT IGNORE INTO seat_template (room_id, row_label, seat_number, seat_type, pos_x, pos_y) SELECT 6, st.row_label, st.seat_number, st.seat_type, st.pos_x, st.pos_y FROM seat_template st WHERE st.room_id = 1 LIMIT 60;
INSERT IGNORE INTO seat_template (room_id, row_label, seat_number, seat_type, pos_x, pos_y) SELECT 7, st.row_label, st.seat_number, st.seat_type, st.pos_x, st.pos_y FROM seat_template st WHERE st.room_id = 1 LIMIT 60;
INSERT IGNORE INTO seat_template (room_id, row_label, seat_number, seat_type, pos_x, pos_y) SELECT 8, st.row_label, st.seat_number, st.seat_type, st.pos_x, st.pos_y FROM seat_template st WHERE st.room_id = 1 LIMIT 60;

INSERT IGNORE INTO combos (code, name, description, price, sort_order, is_active) VALUES
    ('COMBO-SOLO', 'Solo Popcorn & Drink', '1 medium butter popcorn (sweet/salted) + 1 medium soft drink', 79000.00, 1, TRUE),
    ('COMBO-DUO', 'Duo Couple', '1 large popcorn (2 flavors optional) + 2 large soft drinks', 139000.00, 2, TRUE),
    ('COMBO-FAMILY', 'Family Feast', '2 large popcorns + 4 soft drinks + 2 crispy snacks', 219000.00, 3, TRUE),
    ('COMBO-DRINK', 'Large Soft Drink', '1 chilled large Coca-Cola / Sprite / Fanta cup', 35000.00, 4, TRUE);

INSERT IGNORE INTO `seat_base_prices` (`seat_type`, `price`) VALUES
    ('NORMAL', 75000.00),
    ('VIP', 110000.00),
    ('COUPLE', 180000.00),
    ('WHEELCHAIR', 75000.00);

SET FOREIGN_KEY_CHECKS = 1;
