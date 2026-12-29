-- V14__perf_composite_indexes.sql
-- Composite indexes targeting the hottest read/check paths identified in perf audit (2026-12-29):
-- 1. showtime: movie/date/status upcoming queries & room/date/time overlap checks
-- 2. seat_instance: (showtime_id, status) for availability counts and ShowtimeSummaryReadService
-- 3. reservation: (showtime_id, status) for deletion guards and (status, created_at) for day/admin queries
-- 4. payment: (reservation_code, created_at) for BL-05 user transaction history

CREATE INDEX `idx_showtime_movie_date_status`
  ON `showtime` (`movie_id`, `show_date`, `status`);

CREATE INDEX `idx_showtime_room_date_time`
  ON `showtime` (`room_id`, `show_date`, `show_time`);

CREATE INDEX `idx_seat_instance_showtime_status`
  ON `seat_instance` (`showtime_id`, `status`);

CREATE INDEX `idx_reservation_showtime_status`
  ON `reservation` (`showtime_id`, `status`);

CREATE INDEX `idx_reservation_status_created`
  ON `reservation` (`status`, `created_at`);

CREATE INDEX `idx_payment_reservation_created`
  ON `payment` (`reservation_code`, `created_at`);
