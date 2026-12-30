package com.dawn.booking.service;

import com.dawn.common.core.exception.ApiException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

@Service
@RequiredArgsConstructor
public class VerifiedReviewService {

    private static final ZoneId CINEMA_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final JdbcClient jdbcClient;
    private final Clock clock;

    public record MovieReviewDto(Long id, Long userId, String username, int rating, String comment, Instant createdAt) {}
    public record MovieReviewsSummary(double averageRating, int totalReviews, List<MovieReviewDto> items) {}
    public record ReviewEligibility(boolean canReview, boolean alreadyReviewed, String reason) {}
    public record CreateReviewRequest(int rating, String comment) {}

    @Transactional(readOnly = true)
    public MovieReviewsSummary listForMovie(Long movieId) {
        List<MovieReviewDto> items = jdbcClient.sql("""
                SELECT r.id, r.user_id, COALESCE(u.username, 'Khách hàng') AS username,
                       r.rating, r.comment, r.created_at
                FROM review r
                LEFT JOIN users u ON u.id = r.user_id
                WHERE r.movie_id = :movieId AND r.is_active = 1
                ORDER BY r.created_at DESC
                LIMIT 50
                """)
                .param("movieId", movieId)
                .query((rs, rowNum) -> new MovieReviewDto(
                        rs.getLong("id"),
                        rs.getLong("user_id"),
                        rs.getString("username"),
                        rs.getInt("rating"),
                        rs.getString("comment"),
                        rs.getTimestamp("created_at") != null ? rs.getTimestamp("created_at").toInstant() : null
                ))
                .list();

        double avg = items.isEmpty() ? 0.0 : items.stream().mapToInt(MovieReviewDto::rating).average().orElse(0.0);
        return new MovieReviewsSummary(Math.round(avg * 10.0) / 10.0, items.size(), items);
    }

    @Transactional(readOnly = true)
    public ReviewEligibility checkEligibility(Long movieId, Long userId) {
        Integer existing = jdbcClient.sql("SELECT COUNT(*) FROM review WHERE movie_id = :movieId AND user_id = :userId")
                .param("movieId", movieId)
                .param("userId", userId)
                .query(Integer.class)
                .single();
        if (existing != null && existing > 0) {
            return new ReviewEligibility(false, true, "Bạn đã đánh giá phim này rồi.");
        }

        LocalDateTime now = LocalDateTime.now(clock.withZone(CINEMA_ZONE));
        Integer watched = jdbcClient.sql("""
                SELECT COUNT(*)
                FROM reservation r
                JOIN showtime s ON s.id = r.showtime_id
                WHERE r.user_id = :userId
                  AND s.movie_id = :movieId
                  AND r.status = 'CONFIRMED'
                  AND r.is_deleted = 0
                  AND TIMESTAMP(s.show_date, s.show_time) <= :now
                """)
                .param("userId", userId)
                .param("movieId", movieId)
                .param("now", java.sql.Timestamp.valueOf(now))
                .query(Integer.class)
                .single();

        if (watched == null || watched == 0) {
            return new ReviewEligibility(false, false, "Chỉ khách hàng đã mua vé và xem suất chiếu mới có thể đánh giá.");
        }
        return new ReviewEligibility(true, false, null);
    }

    @Transactional
    public MovieReviewDto create(Long movieId, Long userId, CreateReviewRequest request) {
        if (request.rating() < 1 || request.rating() > 5) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Điểm đánh giá phải từ 1 đến 5 sao.");
        }
        ReviewEligibility eligibility = checkEligibility(movieId, userId);
        if (!eligibility.canReview()) {
            throw new ApiException(HttpStatus.CONFLICT, eligibility.reason());
        }
        String comment = request.comment() == null ? null : request.comment().trim();
        if (comment != null && comment.length() > 1000) {
            comment = comment.substring(0, 1000);
        }

        jdbcClient.sql("""
                INSERT INTO review (user_id, movie_id, rating, comment, is_active, moderated, created_at, updated_at)
                VALUES (:userId, :movieId, :rating, :comment, 1, 1, :now, :now)
                """)
                .param("userId", userId)
                .param("movieId", movieId)
                .param("rating", request.rating())
                .param("comment", comment)
                .param("now", java.sql.Timestamp.from(Instant.now(clock)))
                .update();

        return jdbcClient.sql("""
                SELECT r.id, r.user_id, COALESCE(u.username, 'Khách hàng') AS username,
                       r.rating, r.comment, r.created_at
                FROM review r
                LEFT JOIN users u ON u.id = r.user_id
                WHERE r.movie_id = :movieId AND r.user_id = :userId
                """)
                .param("movieId", movieId)
                .param("userId", userId)
                .query((rs, rowNum) -> new MovieReviewDto(
                        rs.getLong("id"),
                        rs.getLong("user_id"),
                        rs.getString("username"),
                        rs.getInt("rating"),
                        rs.getString("comment"),
                        rs.getTimestamp("created_at") != null ? rs.getTimestamp("created_at").toInstant() : null
                ))
                .single();
    }
}
