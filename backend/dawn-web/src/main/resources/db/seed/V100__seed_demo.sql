-- Demo data: users (local demo password: user1234), movies (all currently showing with local posters),
-- vouchers, articles, rolling 7-day non-overlapping showtimes + 180-day history for V9 revenue demo, seat_instance.
-- All dates are relative to CURDATE() / NOW() so every fresh seed is immediately usable.
INSERT IGNORE INTO users (username, email, password, phone, address, email_verified) VALUES
    ('user1', 'user1@test.com', '$2a$10$v/AVN94eluHfZaeaOxTRHO/akchqyaVfqEmh2MeRo0.WDRTEsM0iW', '0123456789', 'Hà Nội', TRUE),
    ('user2', 'user2@test.com', '$2a$10$v/AVN94eluHfZaeaOxTRHO/akchqyaVfqEmh2MeRo0.WDRTEsM0iW', '0123456790', 'Hồ Chí Minh', TRUE),
    ('user3', 'user3@test.com', '$2a$10$v/AVN94eluHfZaeaOxTRHO/akchqyaVfqEmh2MeRo0.WDRTEsM0iW', '0123456791', 'Đà Nẵng', TRUE),
    ('user4', 'user4@test.com', '$2a$10$v/AVN94eluHfZaeaOxTRHO/akchqyaVfqEmh2MeRo0.WDRTEsM0iW', '0123456792', 'Hải Phòng', TRUE),
    ('user5', 'user5@test.com', '$2a$10$v/AVN94eluHfZaeaOxTRHO/akchqyaVfqEmh2MeRo0.WDRTEsM0iW', '0123456793', 'Cần Thơ', TRUE);

INSERT IGNORE INTO user_role (user_id, role_id)
SELECT u.id, r.id FROM users u, roles r WHERE u.username = 'user1' AND r.name = 'USER';
INSERT IGNORE INTO user_role (user_id, role_id)
SELECT u.id, r.id FROM users u, roles r WHERE u.username = 'user2' AND r.name = 'USER';
INSERT IGNORE INTO user_role (user_id, role_id)
SELECT u.id, r.id FROM users u, roles r WHERE u.username = 'user3' AND r.name = 'USER';
INSERT IGNORE INTO user_role (user_id, role_id)
SELECT u.id, r.id FROM users u, roles r WHERE u.username = 'user4' AND r.name = 'USER';
INSERT IGNORE INTO user_role (user_id, role_id)
SELECT u.id, r.id FROM users u, roles r WHERE u.username = 'user5' AND r.name = 'USER';

-- All 10 movies kept as "Đang chiếu" with release_date relative to CURDATE()
INSERT IGNORE INTO movie (id, title, original_title, poster, backdrop, overview, duration, release_date, language, trailer_url, age_rating) VALUES
    (1, 'Siêu nhân', 'Superman', '/assets/posters/poster-1.jpg', '/assets/posters/backdrop-1.jpg', 'Clark Kent cân bằng giữa di sản Krypton và cuộc sống nhân loại tại Metropolis trước mối đe dọa toàn cầu mới.', 143, DATE_SUB(CURDATE(), INTERVAL 5 DAY), 'en', 'https://www.youtube.com/watch?v=example1', 'C13'),
    (2, 'Hành trình thuần hóa rồng', 'How to Train Your Dragon', '/assets/posters/poster-2.jpg', '/assets/posters/backdrop-2.jpg', 'Hiccup kết bạn với chú rồng Răng Sún và thay đổi mãi mãi định kiến giữa người Viking và loài rồng trên đảo Berk.', 104, DATE_SUB(CURDATE(), INTERVAL 9 DAY), 'en', 'https://www.youtube.com/watch?v=example2', 'P'),
    (3, 'Cướp biển Caribbean', 'Pirates of the Caribbean', '/assets/posters/poster-3.jpg', '/assets/posters/backdrop-3.jpg', 'Thuyền trưởng Jack Sparrow cùng Will Turner dấn thân vào đại dương Caribe để phá giải lời nguyền Ngọc Trai Đen.', 143, DATE_SUB(CURDATE(), INTERVAL 12 DAY), 'en', 'https://www.youtube.com/watch?v=example3', 'C13'),
    (4, 'V for Vendetta', 'V for Vendetta', '/assets/posters/poster-4.jpg', '/assets/posters/backdrop-4.jpg', 'Trong tương lai London bị kiểm soát chặt chẽ, một người đeo mặt nạ bí ẩn khơi dậy ngọn lửa tự do.', 132, DATE_SUB(CURDATE(), INTERVAL 16 DAY), 'en', 'https://www.youtube.com/watch?v=example4', 'C16'),
    (5, 'Biệt đội siêu anh hùng: Hồi kết', 'Avengers: Endgame', '/assets/posters/poster-5.jpg', '/assets/posters/backdrop-5.jpg', 'Các Avengers còn lại tập hợp lần cuối để đảo ngược cú búng tay định mệnh và cứu lấy vũ trụ.', 181, DATE_SUB(CURDATE(), INTERVAL 20 DAY), 'en', 'https://www.youtube.com/watch?v=example5', 'C13'),
    (6, 'Người sắt', 'Iron Man', '/assets/posters/poster-6.jpg', '/assets/posters/backdrop-6.jpg', 'Tỷ phú công nghệ Tony Stark chế tạo bộ giáp tối tân để thoát khỏi nơi giam cầm và trở thành Người Sắt.', 126, DATE_SUB(CURDATE(), INTERVAL 24 DAY), 'en', 'https://www.youtube.com/watch?v=example6', 'C13'),
    (7, 'Người dơi: Khởi đầu', 'Batman Begins', '/assets/posters/poster-7.jpg', '/assets/posters/backdrop-7.jpg', 'Hành trình rèn luyện của Bruce Wayne từ nỗi đau quá khứ để trở thành biểu tượng công lý của Gotham.', 140, DATE_SUB(CURDATE(), INTERVAL 28 DAY), 'en', 'https://www.youtube.com/watch?v=example7', 'C13'),
    (8, 'Ma trận', 'The Matrix', '/assets/posters/poster-8.jpg', '/assets/posters/backdrop-8.jpg', 'Hacker Neo khám phá sự thật chấn động rằng thế giới quanh anh chỉ là một chương trình mô phỏng khổng lồ.', 136, DATE_SUB(CURDATE(), INTERVAL 32 DAY), 'en', 'https://www.youtube.com/watch?v=example8', 'C16'),
    (9, 'John Wick', 'John Wick', '/assets/posters/poster-9.jpg', '/assets/posters/backdrop-9.jpg', 'Sát thủ huyền thoại John Wick tái xuất thế giới ngầm New York để đòi lại công lý cho mất mát cuối cùng.', 101, DATE_SUB(CURDATE(), INTERVAL 36 DAY), 'en', 'https://www.youtube.com/watch?v=example9', 'C18'),
    (10, 'Câu chuyện Lego', 'The Lego Movie', '/assets/posters/poster-10.jpg', '/assets/posters/backdrop-10.jpg', 'Chàng công nhân Lego bình thường Emmet vô tình được chọn làm người giải cứu thế giới khỏi âm mưu dán keo.', 100, DATE_SUB(CURDATE(), INTERVAL 40 DAY), 'en', 'https://www.youtube.com/watch?v=example10', 'P');

INSERT IGNORE INTO movie_genre (movie_id, genre_id) VALUES
    (1, 1), (1, 3), (2, 2), (2, 4), (2, 5), (3, 2), (3, 3), (4, 6), (4, 8), (5, 1), (5, 3), (5, 8), (6, 1), (6, 3), (7, 3), (7, 8), (8, 1), (8, 3), (9, 3), (9, 6), (10, 10), (10, 5);

INSERT IGNORE INTO vouchers (name, code, start_at, end_at, quantity_total, min_order_value, discount_type, discount_value, max_discount_amount, category, status, max_per_user) VALUES
    ('Giảm 10% đơn đầu', 'DAWN10', DATE_SUB(NOW(), INTERVAL 30 DAY), DATE_ADD(NOW(), INTERVAL 30 DAY), 100, 50000, 'PERCENT', 10.00, 50000, 'CAMPAIGN', 'ACTIVE', 1),
    ('Giảm 20% cuối tuần', 'WEEKEND20', DATE_SUB(NOW(), INTERVAL 30 DAY), DATE_ADD(NOW(), INTERVAL 30 DAY), 50, 100000, 'PERCENT', 20.00, 100000, 'CAMPAIGN', 'ACTIVE', 1),
    ('50k cho đơn 200k', 'SAVE50', DATE_SUB(NOW(), INTERVAL 30 DAY), DATE_ADD(NOW(), INTERVAL 30 DAY), 200, 200000, 'FIXED', 50000, NULL, 'CAMPAIGN', 'ACTIVE', 1);

INSERT IGNORE INTO article (title, slug, summary, content, author_id, status, type) VALUES
    ('CinePlex khai trương rạp mới', 'cineplex-khai-truong-rap-moi', 'CinePlex mở rộng hệ thống với rạp chiếu phim hiện đại tại Hà Nội.', '<p>CinePlex hân hạnh thông báo khai trương rạp chiếu phim thứ 6 tại Hà Nội...</p>', 1, 'PUBLISHED', 'NEWS'),
    ('Khuyến mãi tháng 7', 'khuyen-mai-thang-7', 'Giảm giá vé xem phim lên đến 20% trong tháng 7.', '<p>Trong tháng 7 này, CinePlex dành tặng ưu đãi đặc biệt...</p>', 1, 'PUBLISHED', 'PROMOTION');

-- 1. Upcoming 7 days (CURDATE() .. CURDATE() + 6): deterministic, non-overlapping per room & slot.
--    8 rooms x 6 slots (09:00..21:30) x 7 days = 336 upcoming showtimes covering all 10 movies evenly.
INSERT INTO showtime (movie_id, room_id, show_date, show_time, end_time, price, vip_price, status)
SELECT
    m.id AS movie_id,
    rm.room_id,
    DATE_ADD(CURDATE(), INTERVAL seq.day DAY) AS show_date,
    slot.show_time,
    SEC_TO_TIME((TIME_TO_SEC(slot.show_time) + m.duration * 60) MOD 86400) AS end_time,
    (CASE WHEN DAYOFWEEK(DATE_ADD(CURDATE(), INTERVAL seq.day DAY)) IN (1, 7) THEN 90000 ELSE 75000 END)
        + (CASE WHEN slot.slot_idx >= 4 THEN 10000 ELSE 0 END) AS price,
    (CASE WHEN DAYOFWEEK(DATE_ADD(CURDATE(), INTERVAL seq.day DAY)) IN (1, 7) THEN 115000 ELSE 100000 END)
        + (CASE WHEN slot.slot_idx >= 4 THEN 10000 ELSE 0 END) AS vip_price,
    'ACTIVE' AS status
FROM (
    SELECT DISTINCT room_id FROM seat_template
) rm
CROSS JOIN (
    SELECT 0 AS day UNION ALL SELECT 1 UNION ALL SELECT 2 UNION ALL SELECT 3
    UNION ALL SELECT 4 UNION ALL SELECT 5 UNION ALL SELECT 6
) seq
CROSS JOIN (
    SELECT 0 AS slot_idx, CAST('09:00:00' AS TIME) AS show_time
    UNION ALL SELECT 1, CAST('11:30:00' AS TIME)
    UNION ALL SELECT 2, CAST('14:00:00' AS TIME)
    UNION ALL SELECT 3, CAST('16:30:00' AS TIME)
    UNION ALL SELECT 4, CAST('19:00:00' AS TIME)
    UNION ALL SELECT 5, CAST('21:30:00' AS TIME)
) slot
JOIN movie m
    ON m.id = (((rm.room_id - 1) * 3 + seq.day * 2 + slot.slot_idx) MOD 10) + 1
WHERE NOT EXISTS (
    SELECT 1
    FROM showtime ex
    WHERE ex.room_id = rm.room_id
      AND ex.show_date = DATE_ADD(CURDATE(), INTERVAL seq.day DAY)
      AND ex.show_time = slot.show_time
);

-- 2. Historical 180 days (6 months: CURDATE() - 180 .. CURDATE() - 1) for V9 revenue analytics demo.
--    2 showtimes/day across rotating rooms & movies = 360 historical showtimes, leaving upcoming seats untouched.
INSERT INTO showtime (movie_id, room_id, show_date, show_time, end_time, price, vip_price, status)
WITH RECURSIVE days AS (
    SELECT 1 AS d
    UNION ALL
    SELECT d + 1 FROM days WHERE d < 180
),
hist_slots AS (
    SELECT
        d,
        DATE_SUB(CURDATE(), INTERVAL d DAY) AS show_date,
        CAST('15:00:00' AS TIME) AS show_time,
        ((d - 1) MOD 8) + 1 AS room_id,
        ((d - 1) MOD 10) + 1 AS movie_id,
        0 AS is_prime
    FROM days
    UNION ALL
    SELECT
        d,
        DATE_SUB(CURDATE(), INTERVAL d DAY) AS show_date,
        CAST('19:30:00' AS TIME) AS show_time,
        ((d + 3) MOD 8) + 1 AS room_id,
        ((d + 4) MOD 10) + 1 AS movie_id,
        1 AS is_prime
    FROM days
)
SELECT
    m.id AS movie_id,
    hs.room_id,
    hs.show_date,
    hs.show_time,
    SEC_TO_TIME((TIME_TO_SEC(hs.show_time) + m.duration * 60) MOD 86400) AS end_time,
    (CASE WHEN DAYOFWEEK(hs.show_date) IN (1, 7) THEN 90000 ELSE 75000 END)
        + (CASE WHEN hs.is_prime = 1 THEN 10000 ELSE 0 END) AS price,
    (CASE WHEN DAYOFWEEK(hs.show_date) IN (1, 7) THEN 115000 ELSE 100000 END)
        + (CASE WHEN hs.is_prime = 1 THEN 10000 ELSE 0 END) AS vip_price,
    'ACTIVE' AS status
FROM hist_slots hs
JOIN movie m ON m.id = hs.movie_id
WHERE EXISTS (SELECT 1 FROM seat_template st WHERE st.room_id = hs.room_id)
  AND NOT EXISTS (
      SELECT 1
      FROM showtime ex
      WHERE ex.room_id = hs.room_id
        AND ex.show_date = hs.show_date
        AND ex.show_time = hs.show_time
  );

-- 3. Generate AVAILABLE seat instances for every showtime missing seats.
INSERT INTO seat_instance (showtime_id, seat_template_id, status, price)
SELECT s.id, st.id, 'AVAILABLE', IF(st.seat_type = 'VIP', s.vip_price, s.price)
FROM showtime s
JOIN seat_template st ON st.room_id = s.room_id
WHERE NOT EXISTS (
    SELECT 1
    FROM seat_instance si
    WHERE si.showtime_id = s.id
      AND si.seat_template_id = st.id
);
