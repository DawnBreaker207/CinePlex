package com.dawn.web.job;

import com.dawn.common.core.scheduling.DistributedSchedulerLock;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;

/**
 * Chunked data-retention scheduler purging old operational records in small batches
 * so long-lived locks never stall OLTP booking transactions.
 * <ul>
 *   <li>Purges {@code outbox} rows with {@code status='SENT'} older than operational retention (default 30d).</li>
 *   <li>Keeps {@code outbox} rows with {@code status='FAILED'} for investigation and alerting.</li>
 *   <li>Purges {@code processed_events} and revoked/expired {@code refresh_token} older than operational retention.</li>
 *   <li>Purges unreferenced {@code reservation} rows in {@code EXPIRED}/{@code CANCELED} older than 90d
 *       (never touches {@code CONFIRMED}, tickets, payments, or combo orders).</li>
 *   <li>{@code audit_log} is intentionally untouched due to DB append-only triggers.</li>
 * </ul>
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class DataRetentionScheduler {

    private static final int BATCH_SIZE = 500;
    private static final int MAX_BATCHES_PER_TABLE = 20;

    private final JdbcTemplate jdbcTemplate;
    private final DistributedSchedulerLock schedulerLock;
    private final Clock clock;

    @Value("${app.retention.operational-days:30}")
    private int operationalDays;

    @Value("${app.retention.expired-reservation-days:90}")
    private int expiredReservationDays;

    @Scheduled(cron = "${app.retention.cron:0 15 3 * * *}", zone = "${app.timezone:Asia/Ho_Chi_Minh}")
    public boolean purgeExpiredOperationalRows() {
        return schedulerLock.executeIfAcquired("data-retention-purge", () -> {
            Timestamp operationalCutoff = Timestamp.from(
                    clock.instant().minus(Duration.ofDays(Math.max(7, operationalDays))));
            Timestamp reservationCutoff = Timestamp.from(
                    clock.instant().minus(Duration.ofDays(Math.max(30, expiredReservationDays))));

            int outboxDeleted = deleteInChunks(
                    "DELETE FROM outbox WHERE status = 'SENT' AND updated_at < ? LIMIT ?",
                    operationalCutoff);
            int processedDeleted = deleteInChunks(
                    "DELETE FROM processed_events WHERE processed_at < ? LIMIT ?",
                    operationalCutoff);
            int tokensDeleted = deleteInChunks(
                    "DELETE FROM refresh_token WHERE (revoked_at IS NOT NULL OR expiry_date < ?) AND created_at < ? LIMIT ?",
                    operationalCutoff, operationalCutoff);
            int reservationsDeleted = deleteInChunks(
                    """
                    DELETE FROM reservation
                    WHERE status IN ('EXPIRED', 'CANCELED')
                      AND created_at < ?
                      AND NOT EXISTS (SELECT 1 FROM ticket t WHERE t.reservation_id = reservation.id)
                      AND NOT EXISTS (SELECT 1 FROM combo_orders co WHERE co.reservation_id = reservation.id)
                      AND NOT EXISTS (SELECT 1 FROM reservation_combos rc WHERE rc.reservation_id = reservation.id)
                      AND NOT EXISTS (SELECT 1 FROM payment p WHERE p.reservation_code = reservation.reservation_code)
                    LIMIT ?
                    """,
                    reservationCutoff);

            log.info("Data retention purge complete: outbox_sent={}, processed_events={}, refresh_token={}, reservations={}",
                    outboxDeleted, processedDeleted, tokensDeleted, reservationsDeleted);
        });
    }

    private int deleteInChunks(String sql, Timestamp cutoff) {
        int total = 0;
        for (int i = 0; i < MAX_BATCHES_PER_TABLE; i++) {
            int deleted = jdbcTemplate.update(sql, cutoff, BATCH_SIZE);
            total += deleted;
            if (deleted < BATCH_SIZE) {
                break;
            }
        }
        return total;
    }

    private int deleteInChunks(String sql, Timestamp cutoff1, Timestamp cutoff2) {
        int total = 0;
        for (int i = 0; i < MAX_BATCHES_PER_TABLE; i++) {
            int deleted = jdbcTemplate.update(sql, cutoff1, cutoff2, BATCH_SIZE);
            total += deleted;
            if (deleted < BATCH_SIZE) {
                break;
            }
        }
        return total;
    }
}
