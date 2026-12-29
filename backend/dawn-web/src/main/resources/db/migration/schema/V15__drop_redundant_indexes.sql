-- V15__drop_redundant_indexes.sql
-- Drops single-column indexes that are exact duplicates of UNIQUE KEYs or leftmost-prefixes
-- of composite indexes added in V14, reducing write amplification and InnoDB buffer pool usage.

DROP INDEX `idx_seat_instance_showtime` ON `seat_instance`;
DROP INDEX `idx_showtime_movie_id` ON `showtime`;
DROP INDEX `idx_showtime_room_id` ON `showtime`;
DROP INDEX `idx_reservation_showtime_id` ON `reservation`;
DROP INDEX `idx_email` ON `users`;
DROP INDEX `idx_username` ON `users`;
DROP INDEX `idx_name` ON `theater`;
