package com.dawn.web.job;

import com.dawn.common.core.scheduling.DistributedSchedulerLock;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.sql.Date;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;

/**
 * Chunked data-retention scheduler purging old operational records and preventing
 * silent DB bloat in small batches so long-lived locks never stall OLTP booking transactions.
 * <ul>
 *   <li>Purges {@code outbox} rows with {@code status='SENT'} older than operational retention (default 30d).</li>
 *   <li>Keeps {@code outbox} rows with {@code status='FAILED'} for investigation and alerting.</li>
 *   <li>Purges {@code processed_events} and revoked/expired {@code refresh_token} older than operational retention.</li>
 *   <li>Purges unreferenced {@code reservation} rows in {@code EXPIRED}/{@code CANCELED} older than 90d
 *       (never touches {@code CONFIRMED}, tickets, payments, or combo orders).</li>
 *   <li>Purges unsold {@code seat_instance} ({@code status='AVAILABLE'}) with {@code show_date} older than 7d
 *       and no {@code ticket} reference (~55% row reduction on the largest table).</li>
 *   <li>Purges unused expired {@code user_voucher} ({@code status IN ('AVAILABLE','EXPIRED')}) older than 90d.</li>
 *   <li>Scrubs {@code payment.gateway_response} and {@code payment.seat_snapshot} after 90d while keeping financial rows.</li>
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
    private int operationalDays = 30;

    @Value("${app.retention.expired-reservation-days:90}")
    private int expiredReservationDays = 90;

    @Value("${app.retention.unsold-seat-days:7}")
    private int unsoldSeatDays = 7;

    @Scheduled(cron = "${app.retention.cron:0 15 3 * * *}", zone = "${app.timezone:Asia/Ho_Chi_Minh}")
    public boolean purgeExpiredOperationalRows() {
        return schedulerLock.executeIfAcquired("data-retention-purge", () -> {
            Timestamp operationalCutoff = Timestamp.from(
                    clock.instant().minus(Duration.ofDays(Math.max(7, operationalDays))));
            Timestamp reservationCutoff = Timestamp.from(
                    clock.instant().minus(Duration.ofDays(Math.max(30, expiredReservationDays))));
            Date seatCutoff = Date.valueOf(
                    LocalDate.now(clock).minusDays(Math.max(1, unsoldSeatDays)));

            int outboxDeleted = updateInChunks(
                    "DELETE FROM outbox WHERE status = 'SENT' AND updated_at < ? LIMIT ?",
                    operationalCutoff);
            int processedDeleted = updateInChunks(
                    "DELETE FROM processed_events WHERE processed_at < ? LIMIT ?",
                    operationalCutoff);
            int tokensDeleted = updateInChunks(
                    "DELETE FROM refresh_token WHERE (revoked_at IS NOT NULL OR expiry_date < ?) AND created_at < ? LIMIT ?",
                    operationalCutoff, operationalCutoff);
            int reservationsDeleted = updateInChunks(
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
            int unsoldSeatsDeleted = updateInChunks(
                    """
                    DELETE FROM seat_instance
                    WHERE status = 'AVAILABLE'
                      AND show_date IS NOT NULL
                      AND show_date < ?
                      AND NOT EXISTS (SELECT 1 FROM ticket t WHERE t.seat_instance_id = seat_instance.id)
                    LIMIT ?
                    """,
                    seatCutoff);
            int expiredVouchersDeleted = updateInChunks(
                    """
                    DELETE FROM user_voucher
                    WHERE status IN ('AVAILABLE', 'EXPIRED')
                      AND expired_at < ?
                    LIMIT ?
                    """,
                    reservationCutoff);
            int paymentsScrubbed = updateInChunks(
                    """
                    UPDATE payment
                    SET gateway_response = NULL, seat_snapshot = NULL
                    WHERE created_at < ?
                      AND (gateway_response IS NOT NULL OR seat_snapshot IS NOT NULL)
                    LIMIT ?
                    """,
                    reservationCutoff);

            log.info("Data retention purge complete: outbox_sent={}, processed_events={}, refresh_token={}, reservations={}, unsold_seats={}, expired_vouchers={}, payments_scrubbed={}",
                    outboxDeleted, processedDeleted, tokensDeleted, reservationsDeleted,
                    unsoldSeatsDeleted, expiredVouchersDeleted, paymentsScrubbed);
        });
    }

    private int updateInChunks(String sql, Object... prefixParams) {
        Object[] args = new Object[prefixParams.length + 1];
        System.arraycopy(prefixParams, 0, args, 0, prefixParams.length);
        args[prefixParams.length] = BATCH_SIZE;

        int total = 0;
        for (int i = 0; i < MAX_BATCHES_PER_TABLE; i++) {
            int affected = jdbcTemplate.update(sql, args);
            total += affected;
            if (affected < BATCH_SIZE) {
                break;
            }
        }
        return total;
    }
}
