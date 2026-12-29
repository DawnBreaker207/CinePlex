package com.dawn.report.repository;

import com.dawn.report.dto.response.PaymentDistribution;
import com.dawn.report.dto.response.RevenuePointResponse;
import com.dawn.report.dto.response.TheaterRoomRevenueRow;
import com.dawn.report.dto.response.TopMovieResponse;
import com.dawn.report.dto.response.TopTheaterResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.Clock;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// Aggregate-then-join per metric to avoid fan-out double counting.
@Repository
@RequiredArgsConstructor
public class DashboardRepository {

    private final JdbcClient jdbcClient;
    private final Clock clock;
    private final DashboardRankingRepository rankingRepository;

    public Double getTotalRevenue(LocalDate from, LocalDate to, Long movieId, Long theaterId) {
        String sql = """
                SELECT COALESCE(SUM(p.amount), 0) AS totalRevenue
                FROM payment p
                JOIN reservation r ON r.id = p.reservation_id
                    AND r.status = 'CONFIRMED'
                    AND r.is_deleted = false
                JOIN showtime s ON s.id = r.showtime_id
                JOIN room rm ON rm.id = s.room_id
                JOIN theater t ON t.id = rm.theater_id
                WHERE p.status = 'PAID'
                    AND (:from IS NULL OR p.paid_at >= :from)
                    AND (:to IS NULL OR p.paid_at < :to)
                    AND (:movieId IS NULL OR s.movie_id = :movieId)
                    AND (:theaterId IS NULL OR rm.theater_id = :theaterId)
                """;

        return jdbcClient.sql(sql)
                .params(DashboardRankingRepository.buildParams(clock, from, to, movieId, theaterId))
                .query(Double.class)
                .single();
    }

    /**
     * High-scale (10M-100M) hybrid revenue read: sums pre-aggregated {@code daily_revenue_rollup}
     * for historical dates ({@code < today}) and adds live raw {@code payment} for {@code today}.
     */
    public Double getTotalRevenueFromRollup(LocalDate from, LocalDate to, Long movieId, Long theaterId) {
        LocalDate today = LocalDate.now(clock);
        LocalDate rollupEnd = (to == null || to.isAfter(today)) ? today : to;

        double historical = 0.0;
        if (from == null || from.isBefore(rollupEnd)) {
            String rollupSql = """
                    SELECT COALESCE(SUM(revenue), 0)
                    FROM daily_revenue_rollup
                    WHERE (:from IS NULL OR stat_date >= :from)
                      AND stat_date < :rollupEnd
                      AND (:movieId IS NULL OR movie_id = :movieId)
                      AND (:theaterId IS NULL OR theater_id = :theaterId)
                    """;
            Map<String, Object> params = new HashMap<>();
            params.put("from", from);
            params.put("rollupEnd", rollupEnd);
            params.put("movieId", movieId);
            params.put("theaterId", theaterId);
            Double h = jdbcClient.sql(rollupSql)
                    .params(params)
                    .query(Double.class)
                    .single();
            historical = h == null ? 0.0 : h;
        }

        double liveToday = 0.0;
        if (to == null || !to.isBefore(today.plusDays(1))) {
            LocalDate liveFrom = (from == null || from.isBefore(today)) ? today : from;
            Double t = getTotalRevenue(liveFrom, to, movieId, theaterId);
            liveToday = t == null ? 0.0 : t;
        }
        return historical + liveToday;
    }

    public Long getTicketsSold(LocalDate from, LocalDate to, Long movieId, Long theaterId) {
        String sql = """
                SELECT COUNT(ti.id) AS ticketsSold
                FROM ticket ti
                JOIN reservation r ON r.id = ti.reservation_id
                    AND r.status = 'CONFIRMED'
                    AND r.is_deleted = false
                JOIN showtime s ON s.id = r.showtime_id
                JOIN room rm ON rm.id = s.room_id
                JOIN theater t ON t.id = rm.theater_id
                WHERE (:from IS NULL OR r.created_at >= :from)
                    AND (:to IS NULL OR r.created_at < :to)
                    AND (:movieId IS NULL OR s.movie_id = :movieId)
                    AND (:theaterId IS NULL OR rm.theater_id = :theaterId)
                """;
        return jdbcClient.sql(sql)
                .params(DashboardRankingRepository.buildParams(clock, from, to, movieId, theaterId))
                .query(Long.class)
                .single();
    }

    public Long getActiveTheaters(LocalDate from, LocalDate to, Long movieId, Long theaterId) {
        String sql = """
                SELECT COUNT(DISTINCT rm.theater_id) AS activeTheaters
                FROM reservation r
                JOIN showtime s ON s.id = r.showtime_id
                JOIN room rm ON rm.id = s.room_id
                JOIN theater t ON t.id = rm.theater_id AND t.is_active = true
                WHERE r.status = 'CONFIRMED'
                    AND r.is_deleted = false
                    AND (:from IS NULL OR r.created_at >= :from)
                    AND (:to IS NULL OR r.created_at < :to)
                    AND (:movieId IS NULL OR s.movie_id = :movieId)
                    AND (:theaterId IS NULL OR rm.theater_id = :theaterId)
                """;
        return jdbcClient.sql(sql)
                .params(DashboardRankingRepository.buildParams(clock, from, to, movieId, theaterId))
                .query(Long.class)
                .single();
    }

    public Double getSeatUtilization(LocalDate from, LocalDate to, Long theaterId) {
        String sql = """
                SELECT COALESCE(ROUND(AVG(utilization), 2), 0.0) AS seatUtilization
                FROM (
                SELECT
                    CASE
                        WHEN rm.total_seats = 0 THEN 0
                        ELSE SUM(CASE WHEN r.id IS NOT NULL THEN 1 ELSE 0 END)
                            / rm.total_seats * 100
                    END AS utilization
                FROM showtime s
                JOIN movie m ON m.id = s.movie_id AND m.is_active = true
                JOIN room rm ON rm.id = s.room_id AND rm.is_active = true
                JOIN theater t ON t.id = rm.theater_id AND t.is_active = true
                LEFT JOIN seat_instance si ON si.showtime_id = s.id
                LEFT JOIN reservation r ON r.id = si.reservation_id
                    AND r.status = 'CONFIRMED' AND r.is_deleted = false
                WHERE s.status = 'ACTIVE'
                    AND (:theaterId IS NULL OR rm.theater_id = :theaterId)
                    AND (:fromDate IS NULL OR s.show_date >= :fromDate)
                    AND (:toDateExclusive IS NULL OR s.show_date < :toDateExclusive)
                GROUP BY s.id
                ) AS t
                """;
        return jdbcClient.sql(sql)
                .params(DashboardRankingRepository.buildParams(clock, from, to, null, theaterId))
                .query(Double.class)
                .single();
    }

    public List<RevenuePointResponse> getRevenueOverTime(LocalDate from, LocalDate to, Long theaterId) {
        String sql = """
                SELECT
                    DATE(TIMESTAMPADD(SECOND, :zoneOffsetSeconds, p.paid_at)) AS date,
                    COALESCE(SUM(p.amount), 0) AS revenue
                FROM payment p
                JOIN reservation r ON r.id = p.reservation_id
                    AND r.status = 'CONFIRMED'
                    AND r.is_deleted = false
                JOIN showtime s ON s.id = r.showtime_id
                JOIN room rm ON rm.id = s.room_id
                JOIN theater t ON t.id = rm.theater_id
                WHERE p.status = 'PAID'
                    AND p.paid_at IS NOT NULL
                    AND (:from IS NULL OR p.paid_at >= :from)
                    AND (:to IS NULL OR p.paid_at < :to)
                    AND (:theaterId IS NULL OR rm.theater_id = :theaterId)
                GROUP BY DATE(TIMESTAMPADD(SECOND, :zoneOffsetSeconds, p.paid_at))
                ORDER BY DATE(TIMESTAMPADD(SECOND, :zoneOffsetSeconds, p.paid_at))
                """;
        return jdbcClient.sql(sql)
                .params(DashboardRankingRepository.buildParams(clock, from, to, null, theaterId))
                .query(RevenuePointResponse.class)
                .list();
    }

    public List<TopMovieResponse> getTopMovies(LocalDate from, LocalDate to) {
        return rankingRepository.getTopMovies(from, to);
    }

    public List<TopTheaterResponse> getTopTheaters(LocalDate from, LocalDate to) {
        return rankingRepository.getTopTheaters(from, to);
    }

    public List<PaymentDistribution> getPaymentDistribution(LocalDate from, LocalDate to) {
        return rankingRepository.getPaymentDistribution(from, to);
    }

    public List<TheaterRoomRevenueRow> getTheaterRoomRevenue(LocalDate from, LocalDate to) {
        return rankingRepository.getTheaterRoomRevenue(from, to);
    }
}
