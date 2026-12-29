package com.dawn.report.job;

import com.dawn.common.core.scheduling.DistributedSchedulerLock;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDate;

/**
 * Incrementally aggregates yesterday + today into {@code daily_revenue_rollup}
 * so multi-year Dashboard queries at 10M-100M payment/ticket scale scan ~365 rollup rows/year
 * instead of joining millions of raw OLTP rows.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class DailyRevenueRollupJob {

    private final JdbcTemplate jdbcTemplate;
    private final DistributedSchedulerLock schedulerLock;
    private final Clock clock;

    @Scheduled(cron = "${app.rollup.cron:0 5 * * * *}", zone = "${app.timezone:Asia/Ho_Chi_Minh}")
    public boolean refreshRecentDays() {
        return schedulerLock.executeIfAcquired("daily-revenue-rollup", () -> {
            LocalDate today = LocalDate.now(clock);
            int updated = upsertDateRange(today.minusDays(1), today.plusDays(1));
            log.debug("Daily revenue rollup refreshed {} row(s) for {}..{}", updated, today.minusDays(1), today);
        });
    }

    public int upsertDateRange(LocalDate fromInclusive, LocalDate toExclusive) {
        Timestamp fromTs = Timestamp.from(fromInclusive.atStartOfDay(clock.getZone()).toInstant());
        Timestamp toTs = Timestamp.from(toExclusive.atStartOfDay(clock.getZone()).toInstant());
        return jdbcTemplate.update(
                """
                INSERT INTO daily_revenue_rollup (stat_date, theater_id, movie_id, paid_orders, tickets_sold, revenue)
                SELECT
                    DATE(p.paid_at) AS stat_date,
                    rm.theater_id,
                    s.movie_id,
                    COUNT(DISTINCT r.id) AS paid_orders,
                    COALESCE(SUM(tc.ticket_count), 0) AS tickets_sold,
                    COALESCE(SUM(p.amount), 0) AS revenue
                FROM payment p
                JOIN reservation r ON r.reservation_code = p.reservation_code
                    AND r.status = 'CONFIRMED' AND r.is_deleted = 0
                JOIN showtime s ON s.id = r.showtime_id
                JOIN room rm ON rm.id = s.room_id
                LEFT JOIN (
                    SELECT reservation_id, COUNT(*) AS ticket_count
                    FROM ticket
                    GROUP BY reservation_id
                ) tc ON tc.reservation_id = r.id
                WHERE p.status = 'PAID' AND p.paid_at >= ? AND p.paid_at < ?
                GROUP BY DATE(p.paid_at), rm.theater_id, s.movie_id
                ON DUPLICATE KEY UPDATE
                    paid_orders = VALUES(paid_orders),
                    tickets_sold = VALUES(tickets_sold),
                    revenue = VALUES(revenue)
                """,
                fromTs, toTs);
    }
}
