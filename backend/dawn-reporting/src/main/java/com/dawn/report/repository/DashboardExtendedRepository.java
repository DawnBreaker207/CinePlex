package com.dawn.report.repository;

import com.dawn.report.dto.response.DashboardExtendedResponse.CashflowTrendPoint;
import com.dawn.report.dto.response.DashboardExtendedResponse.ChannelPoint;
import com.dawn.report.dto.response.DashboardExtendedResponse.GenreRevenuePoint;
import com.dawn.report.dto.response.DashboardExtendedResponse.PaymentStatusPoint;
import com.dawn.report.dto.response.DashboardExtendedResponse.PeakHourCell;
import com.dawn.report.dto.response.DashboardExtendedResponse.SeatTypePoint;
import com.dawn.report.dto.response.DashboardExtendedResponse.TicketComboPoint;
import com.dawn.report.dto.response.DashboardExtendedResponse.TopComboPoint;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@Repository
@RequiredArgsConstructor
public class DashboardExtendedRepository {

    private final JdbcClient jdbcClient;
    private final Clock clock;

    public List<ChannelPoint> getChannelBreakdown(LocalDate from, LocalDate to, Long movieId, Long theaterId) {
        String sql = """
                SELECT
                    r.channel AS channel,
                    COUNT(DISTINCT r.id) AS orders,
                    COALESCE(SUM(p.amount), 0) AS revenue
                FROM reservation r
                JOIN showtime s ON s.id = r.showtime_id
                JOIN room rm ON rm.id = s.room_id
                LEFT JOIN payment p ON p.reservation_id = r.id AND p.status = 'PAID'
                WHERE r.status = 'CONFIRMED'
                  AND r.is_deleted = false
                  AND (:from IS NULL OR r.created_at >= :from)
                  AND (:to IS NULL OR r.created_at < :to)
                  AND (:movieId IS NULL OR s.movie_id = :movieId)
                  AND (:theaterId IS NULL OR rm.theater_id = :theaterId)
                GROUP BY r.channel
                ORDER BY revenue DESC
                """;
        return jdbcClient.sql(sql)
                .params(DashboardRankingRepository.buildParams(clock, from, to, movieId, theaterId))
                .query(ChannelPoint.class)
                .list();
    }

    public List<PaymentStatusPoint> getPaymentStatusFunnel(LocalDate from, LocalDate to, Long movieId, Long theaterId) {
        String sql = """
                SELECT
                    p.status AS status,
                    COUNT(*) AS count,
                    COALESCE(SUM(p.amount), 0) AS amount
                FROM payment p
                JOIN reservation r ON r.id = p.reservation_id AND r.is_deleted = false
                JOIN showtime s ON s.id = r.showtime_id
                JOIN room rm ON rm.id = s.room_id
                WHERE (:from IS NULL OR p.created_at >= :from)
                  AND (:to IS NULL OR p.created_at < :to)
                  AND (:movieId IS NULL OR s.movie_id = :movieId)
                  AND (:theaterId IS NULL OR rm.theater_id = :theaterId)
                GROUP BY p.status
                ORDER BY count DESC
                """;
        return jdbcClient.sql(sql)
                .params(DashboardRankingRepository.buildParams(clock, from, to, movieId, theaterId))
                .query(PaymentStatusPoint.class)
                .list();
    }

    public List<TicketComboPoint> getTicketVsComboOverTime(LocalDate from, LocalDate to, Long movieId, Long theaterId) {
        String sql = """
                SELECT
                    u.stat_date AS date,
                    COALESCE(SUM(u.ticket_rev), 0) AS ticketRevenue,
                    COALESCE(SUM(u.combo_rev), 0) AS comboRevenue
                FROM (
                    SELECT
                        DATE(TIMESTAMPADD(SECOND, :zoneOffsetSeconds, r.created_at)) AS stat_date,
                        GREATEST(r.total_amount - COALESCE(r.combo_amount, 0), 0) AS ticket_rev,
                        COALESCE(r.combo_amount, 0) AS combo_rev
                    FROM reservation r
                    JOIN showtime s ON s.id = r.showtime_id
                    JOIN room rm ON rm.id = s.room_id
                    WHERE r.status = 'CONFIRMED'
                      AND r.is_deleted = false
                      AND (:from IS NULL OR r.created_at >= :from)
                      AND (:to IS NULL OR r.created_at < :to)
                      AND (:movieId IS NULL OR s.movie_id = :movieId)
                      AND (:theaterId IS NULL OR rm.theater_id = :theaterId)
                    UNION ALL
                    SELECT
                        DATE(TIMESTAMPADD(SECOND, :zoneOffsetSeconds, co.created_at)) AS stat_date,
                        0 AS ticket_rev,
                        co.total_amount AS combo_rev
                    FROM combo_orders co
                    WHERE co.reservation_id IS NULL
                      AND co.status IN ('CONFIRMED', 'COLLECTED')
                      AND (:movieId IS NULL AND :theaterId IS NULL)
                      AND (:from IS NULL OR co.created_at >= :from)
                      AND (:to IS NULL OR co.created_at < :to)
                ) u
                GROUP BY u.stat_date
                ORDER BY u.stat_date ASC
                """;
        return jdbcClient.sql(sql)
                .params(DashboardRankingRepository.buildParams(clock, from, to, movieId, theaterId))
                .query(TicketComboPoint.class)
                .list();
    }

    public List<TopComboPoint> getTopCombos(LocalDate from, LocalDate to, Long movieId, Long theaterId) {
        String sql = """
                SELECT
                    c.name AS comboName,
                    COALESCE(SUM(x.qty), 0) AS quantitySold,
                    COALESCE(SUM(x.rev), 0) AS revenue
                FROM combos c
                JOIN (
                    SELECT rc.combo_id, rc.quantity AS qty, rc.subtotal AS rev
                    FROM reservation_combos rc
                    JOIN reservation r ON r.id = rc.reservation_id
                        AND r.status = 'CONFIRMED' AND r.is_deleted = false
                    JOIN showtime s ON s.id = r.showtime_id
                    JOIN room rm ON rm.id = s.room_id
                    WHERE (:from IS NULL OR r.created_at >= :from)
                      AND (:to IS NULL OR r.created_at < :to)
                      AND (:movieId IS NULL OR s.movie_id = :movieId)
                      AND (:theaterId IS NULL OR rm.theater_id = :theaterId)
                    UNION ALL
                    SELECT coi.combo_id, coi.quantity AS qty, coi.subtotal AS rev
                    FROM combo_order_items coi
                    JOIN combo_orders co ON co.id = coi.combo_order_id
                    WHERE co.reservation_id IS NULL
                      AND co.status IN ('CONFIRMED', 'COLLECTED')
                      AND (:movieId IS NULL AND :theaterId IS NULL)
                      AND (:from IS NULL OR co.created_at >= :from)
                      AND (:to IS NULL OR co.created_at < :to)
                ) x ON x.combo_id = c.id
                GROUP BY c.id, c.name
                ORDER BY revenue DESC
                LIMIT 6
                """;
        return jdbcClient.sql(sql)
                .params(DashboardRankingRepository.buildParams(clock, from, to, movieId, theaterId))
                .query(TopComboPoint.class)
                .list();
    }

    public List<PeakHourCell> getPeakHourHeatmap(LocalDate from, LocalDate to, Long movieId, Long theaterId) {
        String sql = """
                SELECT
                    DAYOFWEEK(s.show_date) AS dayOfWeek,
                    HOUR(s.show_time) AS hourSlot,
                    COUNT(ti.id) AS ticketsSold
                FROM ticket ti
                JOIN reservation r ON r.id = ti.reservation_id
                    AND r.status = 'CONFIRMED' AND r.is_deleted = false
                JOIN showtime s ON s.id = r.showtime_id
                JOIN room rm ON rm.id = s.room_id
                WHERE (:from IS NULL OR r.created_at >= :from)
                  AND (:to IS NULL OR r.created_at < :to)
                  AND (:movieId IS NULL OR s.movie_id = :movieId)
                  AND (:theaterId IS NULL OR rm.theater_id = :theaterId)
                GROUP BY DAYOFWEEK(s.show_date), HOUR(s.show_time)
                ORDER BY dayOfWeek ASC, hourSlot ASC
                """;
        return jdbcClient.sql(sql)
                .params(DashboardRankingRepository.buildParams(clock, from, to, movieId, theaterId))
                .query(PeakHourCell.class)
                .list();
    }

    public List<GenreRevenuePoint> getGenreRevenue(LocalDate from, LocalDate to, Long movieId, Long theaterId) {
        String sql = """
                SELECT
                    g.name AS genreName,
                    COALESCE(SUM(mv.tickets_sold), 0) AS ticketsSold,
                    COALESCE(SUM(mv.revenue), 0) AS revenue
                FROM genre g
                JOIN movie_genre mg ON mg.genre_id = g.id
                JOIN (
                    SELECT
                        s.movie_id,
                        COUNT(ti.id) AS tickets_sold,
                        COALESCE(SUM(ti.price), 0) AS revenue
                    FROM ticket ti
                    JOIN reservation r ON r.id = ti.reservation_id
                        AND r.status = 'CONFIRMED' AND r.is_deleted = false
                    JOIN showtime s ON s.id = r.showtime_id
                    JOIN room rm ON rm.id = s.room_id
                    WHERE (:from IS NULL OR r.created_at >= :from)
                      AND (:to IS NULL OR r.created_at < :to)
                      AND (:movieId IS NULL OR s.movie_id = :movieId)
                      AND (:theaterId IS NULL OR rm.theater_id = :theaterId)
                    GROUP BY s.movie_id
                ) mv ON mv.movie_id = mg.movie_id
                GROUP BY g.id, g.name
                ORDER BY revenue DESC
                LIMIT 8
                """;
        return jdbcClient.sql(sql)
                .params(DashboardRankingRepository.buildParams(clock, from, to, movieId, theaterId))
                .query(GenreRevenuePoint.class)
                .list();
    }

    public List<SeatTypePoint> getSeatTypeMix(LocalDate from, LocalDate to, Long movieId, Long theaterId) {
        String sql = """
                SELECT
                    ti.ticket_type AS seatType,
                    COUNT(ti.id) AS ticketsSold,
                    COALESCE(SUM(ti.price), 0) AS revenue
                FROM ticket ti
                JOIN reservation r ON r.id = ti.reservation_id
                    AND r.status = 'CONFIRMED' AND r.is_deleted = false
                JOIN showtime s ON s.id = r.showtime_id
                JOIN room rm ON rm.id = s.room_id
                WHERE (:from IS NULL OR r.created_at >= :from)
                  AND (:to IS NULL OR r.created_at < :to)
                  AND (:movieId IS NULL OR s.movie_id = :movieId)
                  AND (:theaterId IS NULL OR rm.theater_id = :theaterId)
                GROUP BY ti.ticket_type
                ORDER BY revenue DESC
                """;
        return jdbcClient.sql(sql)
                .params(DashboardRankingRepository.buildParams(clock, from, to, movieId, theaterId))
                .query(SeatTypePoint.class)
                .list();
    }

    public List<CashflowTrendPoint> getCashflowTrend(LocalDate from, LocalDate to) {
        Map<String, Object> params = DashboardRankingRepository.buildParams(clock, from, to, null, null);
        String sql = """
                SELECT
                    shift_date AS shiftDate,
                    expected_cash AS cashAmount,
                    card_amount AS cardAmount,
                    transfer_amount AS transferAmount,
                    refund_amount AS refundAmount,
                    cash_variance AS cashVariance
                FROM shift_reconciliation
                WHERE (:fromDate IS NULL OR shift_date >= :fromDate)
                  AND (:toDateExclusive IS NULL OR shift_date < :toDateExclusive)
                ORDER BY shift_date ASC
                """;
        List<CashflowTrendPoint> rows = jdbcClient.sql(sql)
                .params(params)
                .query(CashflowTrendPoint.class)
                .list();
        if (!rows.isEmpty()) {
            return rows;
        }
        String fallbackSql = """
                SELECT
                    s.shift_date AS shiftDate,
                    s.expected_cash AS cashAmount,
                    s.card_amount AS cardAmount,
                    s.transfer_amount AS transferAmount,
                    s.refund_amount AS refundAmount,
                    s.cash_variance AS cashVariance
                FROM (
                    SELECT shift_date, expected_cash, card_amount, transfer_amount, refund_amount, cash_variance
                    FROM shift_reconciliation
                    ORDER BY shift_date DESC
                    LIMIT 14
                ) s
                ORDER BY s.shift_date ASC
                """;
        return jdbcClient.sql(fallbackSql).query(CashflowTrendPoint.class).list();
    }
}
