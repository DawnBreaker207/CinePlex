package com.dawn.report.repository;

import com.dawn.report.dto.response.PaymentDistribution;
import com.dawn.report.dto.response.TheaterRoomRevenueRow;
import com.dawn.report.dto.response.TopMovieResponse;
import com.dawn.report.dto.response.TopTheaterResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Repository
@RequiredArgsConstructor
public class DashboardRankingRepository {

    private final JdbcClient jdbcClient;
    private final Clock clock;

    public List<TopMovieResponse> getTopMovies(LocalDate from, LocalDate to) {
        // aggregate-then-join: tickets and revenue aggregated per movie to avoid double counting
        String sql = """
                SELECT
                    m.title AS movieName,
                    COALESCE(tk.ticketSold, 0) AS ticketSold,
                    COALESCE(pv.revenue, 0) AS revenue
                FROM movie m
                LEFT JOIN (
                    SELECT s.movie_id, COUNT(ti.id) AS ticketSold
                    FROM reservation r
                    JOIN showtime s ON s.id = r.showtime_id
                    JOIN ticket ti ON ti.reservation_id = r.id
                    WHERE r.is_deleted = false
                        AND r.status = 'CONFIRMED'
                        AND (:from IS NULL OR r.created_at >= :from)
                        AND (:to IS NULL OR r.created_at < :to)
                    GROUP BY s.movie_id
                ) tk ON tk.movie_id = m.id
                LEFT JOIN (
                    SELECT s.movie_id, SUM(p.amount) AS revenue
                    FROM payment p
                    JOIN reservation r ON r.id = p.reservation_id
                        AND r.status = 'CONFIRMED' AND r.is_deleted = false
                    JOIN showtime s ON s.id = r.showtime_id
                    WHERE p.status = 'PAID'
                        AND (:from IS NULL OR p.paid_at >= :from)
                        AND (:to IS NULL OR p.paid_at < :to)
                    GROUP BY s.movie_id
                ) pv ON pv.movie_id = m.id
                ORDER BY ticketSold DESC
                LIMIT 5
                """;
        return jdbcClient.sql(sql)
                .params(buildParams(clock, from, to, null, null))
                .query(TopMovieResponse.class)
                .list();
    }

    public List<TopTheaterResponse> getTopTheaters(LocalDate from, LocalDate to) {
        String sql = """
                SELECT
                    t.name AS theaterName,
                    COALESCE(tk.ticketSold, 0) AS ticketsSold,
                    COALESCE(pv.revenue, 0) AS totalRevenue
                FROM theater t
                LEFT JOIN (
                    SELECT rm.theater_id, COUNT(ti.id) AS ticketSold
                    FROM reservation r
                    JOIN showtime s ON s.id = r.showtime_id
                    JOIN room rm ON rm.id = s.room_id
                    JOIN ticket ti ON ti.reservation_id = r.id
                    WHERE r.is_deleted = false
                        AND r.status = 'CONFIRMED'
                        AND (:from IS NULL OR r.created_at >= :from)
                        AND (:to IS NULL OR r.created_at < :to)
                    GROUP BY rm.theater_id
                ) tk ON tk.theater_id = t.id
                LEFT JOIN (
                    SELECT rm.theater_id, SUM(p.amount) AS revenue
                    FROM payment p
                    JOIN reservation r ON r.id = p.reservation_id
                        AND r.status = 'CONFIRMED' AND r.is_deleted = false
                    JOIN showtime s ON s.id = r.showtime_id
                    JOIN room rm ON rm.id = s.room_id
                    WHERE p.status = 'PAID'
                        AND (:from IS NULL OR p.paid_at >= :from)
                        AND (:to IS NULL OR p.paid_at < :to)
                    GROUP BY rm.theater_id
                ) pv ON pv.theater_id = t.id
                ORDER BY ticketsSold DESC
                LIMIT 5
                """;
        return jdbcClient.sql(sql)
                .params(buildParams(clock, from, to, null, null))
                .query(TopTheaterResponse.class)
                .list();
    }

    public List<PaymentDistribution> getPaymentDistribution(LocalDate from, LocalDate to) {
        String sql = """
                SELECT
                    p.method AS method,
                    COUNT(DISTINCT r.id) AS count,
                    COALESCE(SUM(p.amount), 0) AS amount
                FROM payment p
                JOIN reservation r ON r.id = p.reservation_id
                    AND r.status = 'CONFIRMED'
                    AND r.is_deleted = false
                WHERE p.status = 'PAID'
                    AND (:from IS NULL OR p.paid_at >= :from)
                    AND (:to IS NULL OR p.paid_at < :to)
                GROUP BY p.method
                """;
        return jdbcClient.sql(sql)
                .params(buildParams(clock, from, to, null, null))
                .query(PaymentDistribution.class)
                .list();
    }

    // Theater -> room hierarchy rows for Jasper; one grain per subquery (payment / ticket / reservation).
    public List<TheaterRoomRevenueRow> getTheaterRoomRevenue(LocalDate from, LocalDate to) {
        String sql = """
                SELECT
                    t.name                      AS theaterName,
                    rm.name                     AS roomName,
                    COALESCE(tk.ticketsSold, 0) AS ticketsSold,
                    COALESCE(bk.bookedValue, 0) AS bookedValue,
                    COALESCE(pd.paidValue, 0)   AS paidRevenue
                FROM theater t
                JOIN room rm ON rm.theater_id = t.id
                LEFT JOIN (
                    SELECT s.room_id, SUM(r.total_amount) AS bookedValue
                    FROM reservation r
                    JOIN showtime s ON s.id = r.showtime_id
                    WHERE r.is_deleted = FALSE
                        AND r.status = 'CONFIRMED'
                        AND (:from IS NULL OR r.created_at >= :from)
                        AND (:to IS NULL OR r.created_at < :to)
                    GROUP BY s.room_id
                ) bk ON bk.room_id = rm.id
                LEFT JOIN (
                    SELECT s.room_id, COUNT(ti.id) AS ticketsSold
                    FROM ticket ti
                    JOIN reservation r ON r.id = ti.reservation_id
                        AND r.is_deleted = FALSE
                        AND r.status = 'CONFIRMED'
                    JOIN showtime s ON s.id = r.showtime_id
                    WHERE (:from IS NULL OR r.created_at >= :from)
                        AND (:to IS NULL OR r.created_at < :to)
                    GROUP BY s.room_id
                ) tk ON tk.room_id = rm.id
                LEFT JOIN (
                    SELECT s.room_id, SUM(p.amount) AS paidValue
                    FROM payment p
                    JOIN reservation r ON r.id = p.reservation_id
                        AND r.status = 'CONFIRMED' AND r.is_deleted = FALSE
                    JOIN showtime s ON s.id = r.showtime_id
                    WHERE p.status = 'PAID'
                        AND (:from IS NULL OR p.paid_at >= :from)
                        AND (:to IS NULL OR p.paid_at < :to)
                    GROUP BY s.room_id
                ) pd ON pd.room_id = rm.id
                ORDER BY t.name, rm.name
                """;
        return jdbcClient.sql(sql)
                .params(buildParams(clock, from, to, null, null))
                .query(TheaterRoomRevenueRow.class)
                .list();
    }

    static Map<String, Object> buildParams(
            Clock clock, LocalDate from, LocalDate to, Long movieId, Long theaterId) {
        LocalDateTime fromUtc = toUtcStart(clock, from);
        LocalDateTime toUtcExclusive = toUtcStart(clock, to != null ? to.plusDays(1) : null);
        int zoneOffsetSeconds = clock.getZone().getRules().getOffset(Instant.now(clock)).getTotalSeconds();
        Map<String, Object> params = new HashMap<>();
        params.put("from", fromUtc);
        params.put("to", toUtcExclusive);
        params.put("fromDate", from);
        params.put("toDateExclusive", to != null ? to.plusDays(1) : null);
        params.put("zoneOffsetSeconds", zoneOffsetSeconds);
        params.put("movieId", movieId);
        params.put("theaterId", theaterId);
        return params;
    }

    private static LocalDateTime toUtcStart(Clock clock, LocalDate date) {
        return date != null
                ? date.atStartOfDay(clock.getZone()).toInstant().atOffset(ZoneOffset.UTC).toLocalDateTime()
                : null;
    }
}
