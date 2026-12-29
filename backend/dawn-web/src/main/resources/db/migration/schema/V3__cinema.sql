-- V3__cinema.sql: Theaters, rooms, seat templates, showtimes, and seat instances
SET FOREIGN_KEY_CHECKS = 0;

CREATE TABLE `theater` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `name` varchar(255) COLLATE utf8mb4_unicode_ci NOT NULL,
  `location` varchar(255) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `is_active` tinyint(1) NOT NULL DEFAULT '1',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `name` (`name`),
  KEY `idx_name` (`name`),
  KEY `idx_is_active` (`is_active`),
  KEY `idx_theater_name_active` (`name`,`is_active`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE `room` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `theater_id` bigint NOT NULL,
  `name` varchar(100) COLLATE utf8mb4_unicode_ci NOT NULL,
  `room_type` varchar(20) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT '2D',
  `total_seats` int NOT NULL DEFAULT '0',
  `is_active` tinyint(1) NOT NULL DEFAULT '1',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_room_theater_name` (`theater_id`,`name`),
  KEY `idx_room_theater_id` (`theater_id`),
  KEY `idx_room_theater_name_active` (`theater_id`,`name`,`is_active`),
  CONSTRAINT `fk_room_theater` FOREIGN KEY (`theater_id`) REFERENCES `theater` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE `seat_template` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `room_id` bigint NOT NULL,
  `row_label` varchar(5) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT 'Seat row: A, B, C...',
  `seat_number` int NOT NULL COMMENT 'Seat number in row',
  `seat_type` enum('NORMAL','VIP','COUPLE','WHEELCHAIR') COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'NORMAL',
  `pos_x` int NOT NULL DEFAULT '0' COMMENT 'X on UI seat map',
  `pos_y` int NOT NULL DEFAULT '0' COMMENT 'Y on UI seat map',
  `is_active` tinyint(1) NOT NULL DEFAULT '1',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_seat_room_position` (`room_id`,`row_label`,`seat_number`),
  KEY `idx_seat_template_room` (`room_id`),
  KEY `idx_seat_room_position_active` (`room_id`,`row_label`,`seat_number`,`is_active`),
  CONSTRAINT `fk_seat_template_room` FOREIGN KEY (`room_id`) REFERENCES `room` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE `showtime` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `movie_id` bigint NOT NULL,
  `room_id` bigint NOT NULL,
  `show_date` date NOT NULL,
  `show_time` time NOT NULL,
  `end_time` time DEFAULT NULL,
  `price` decimal(10,2) NOT NULL DEFAULT '0.00',
  `vip_price` decimal(10,2) DEFAULT NULL,
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `status` varchar(20) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'ACTIVE',
  PRIMARY KEY (`id`),
  KEY `idx_showtime_movie_id` (`movie_id`),
  KEY `idx_showtime_room_id` (`room_id`),
  KEY `idx_showtime_date` (`show_date`),
  CONSTRAINT `fk_showtime_movie` FOREIGN KEY (`movie_id`) REFERENCES `movie` (`id`) ON DELETE RESTRICT,
  CONSTRAINT `fk_showtime_room` FOREIGN KEY (`room_id`) REFERENCES `room` (`id`) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE `seat_instance` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `showtime_id` bigint NOT NULL,
  `seat_template_id` bigint NOT NULL,
  `status` enum('AVAILABLE','BOOKED','RESERVED') COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'AVAILABLE',
  `reserved_until` datetime DEFAULT NULL,
  `reservation_id` bigint DEFAULT NULL,
  `price` decimal(10,2) NOT NULL,
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `version` bigint NOT NULL DEFAULT '0',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_seat_showtime` (`showtime_id`,`seat_template_id`),
  KEY `fk_seat_instance_template` (`seat_template_id`),
  KEY `idx_seat_instance_reservation` (`reservation_id`),
  KEY `idx_seat_instance_showtime` (`showtime_id`),
  CONSTRAINT `fk_seat_instance_reservation` FOREIGN KEY (`reservation_id`) REFERENCES `reservation` (`id`) ON DELETE SET NULL,
  CONSTRAINT `fk_seat_instance_showtime` FOREIGN KEY (`showtime_id`) REFERENCES `showtime` (`id`) ON DELETE CASCADE,
  CONSTRAINT `fk_seat_instance_template` FOREIGN KEY (`seat_template_id`) REFERENCES `seat_template` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

SET FOREIGN_KEY_CHECKS = 1;
