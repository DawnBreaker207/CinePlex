package com.dawn.web.job;

import com.dawn.common.core.scheduling.DistributedSchedulerLock;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.observation.annotation.Observed;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Nightly financial and seat-inventory invariant audit reconciling
 * {@code reservation <-> ticket <-> seat_instance <-> payment}.
 * Uses a rolling lookback window (default 7 days, matching Auction Q5: 34.5x faster)
 * so nightly runs remain bounded at 10M-100M rows; set {@code lookback-days=0} for full quarterly audits.
 */
@Component
@Slf4j
public class InvariantAuditJob {

    private final JdbcTemplate jdbcTemplate;
    private final DistributedSchedulerLock schedulerLock;
    private final MeterRegistry meterRegistry;
    private final Clock clock;
    private final AtomicLong lastAnomalyCount = new AtomicLong(0);

    @Value("${app.invariant-audit.lookback-days:7}")
    private int lookbackDays = 7;

    @Autowired
    public InvariantAuditJob(
            JdbcTemplate jdbcTemplate,
            DistributedSchedulerLock schedulerLock,
            MeterRegistry meterRegistry,
            Clock clock) {
        this.jdbcTemplate = jdbcTemplate;
        this.schedulerLock = schedulerLock;
        this.meterRegistry = meterRegistry;
        this.clock = clock;
    }

    InvariantAuditJob(
            JdbcTemplate jdbcTemplate,
            DistributedSchedulerLock schedulerLock,
            MeterRegistry meterRegistry) {
        this(jdbcTemplate, schedulerLock, meterRegistry, Clock.systemUTC());
    }

    @Scheduled(cron = "${app.invariant-audit.cron:0 45 3 * * *}", zone = "${app.timezone:Asia/Ho_Chi_Minh}")
    @Observed(name = "cineplex.audit.invariant")
    public boolean runAudit() {
        return schedulerLock.executeIfAcquired("invariant-audit-job", () -> {
            Timestamp since = lookbackDays > 0
                    ? Timestamp.from(clock.instant().minus(Duration.ofDays(lookbackDays)))
                    : null;

            long confirmedWithoutPayment = since == null
                    ? count("""
                            SELECT COUNT(*) FROM reservation r
                            WHERE r.status = 'CONFIRMED' AND r.is_deleted = 0
                              AND NOT EXISTS (
                                  SELECT 1 FROM payment p
                                  WHERE p.reservation_code = r.reservation_code AND p.status = 'PAID'
                              )
                            """)
                    : count("""
                            SELECT COUNT(*) FROM reservation r
                            WHERE r.status = 'CONFIRMED' AND r.is_deleted = 0 AND r.updated_at >= ?
                              AND NOT EXISTS (
                                  SELECT 1 FROM payment p
                                  WHERE p.reservation_code = r.reservation_code AND p.status = 'PAID'
                              )
                            """, since);

            long paidWithoutConfirmed = since == null
                    ? count("""
                            SELECT COUNT(*) FROM payment p
                            JOIN reservation r ON r.reservation_code = p.reservation_code
                            WHERE p.status = 'PAID' AND r.status NOT IN ('CONFIRMED', 'REFUNDED')
                            """)
                    : count("""
                            SELECT COUNT(*) FROM payment p
                            JOIN reservation r ON r.reservation_code = p.reservation_code
                            WHERE p.status = 'PAID' AND p.paid_at >= ? AND r.status NOT IN ('CONFIRMED', 'REFUNDED')
                            """, since);

            long bookedSeatWithoutTicket = since == null
                    ? count("""
                            SELECT COUNT(*) FROM seat_instance si
                            WHERE si.status = 'BOOKED'
                              AND NOT EXISTS (SELECT 1 FROM ticket t WHERE t.seat_instance_id = si.id)
                            """)
                    : count("""
                            SELECT COUNT(*) FROM seat_instance si
                            WHERE si.status = 'BOOKED' AND si.updated_at >= ?
                              AND NOT EXISTS (SELECT 1 FROM ticket t WHERE t.seat_instance_id = si.id)
                            """, since);

            long ticketOnAvailableSeat = since == null
                    ? count("""
                            SELECT COUNT(*) FROM ticket t
                            JOIN seat_instance si ON si.id = t.seat_instance_id
                            WHERE si.status = 'AVAILABLE'
                            """)
                    : count("""
                            SELECT COUNT(*) FROM ticket t
                            JOIN seat_instance si ON si.id = t.seat_instance_id
                            WHERE si.status = 'AVAILABLE' AND si.updated_at >= ?
                            """, since);

            long total = confirmedWithoutPayment + paidWithoutConfirmed + bookedSeatWithoutTicket + ticketOnAvailableSeat;
            lastAnomalyCount.set(total);
            meterRegistry.gauge("cineplex.invariant.anomalies", lastAnomalyCount);

            if (total > 0) {
                log.error("Invariant audit (lookback={}d) detected {} anomaly(ies): confirmedNoPay={}, paidNotConfirmed={}, bookedNoTicket={}, ticketOnAvailable={}",
                        lookbackDays, total, confirmedWithoutPayment, paidWithoutConfirmed, bookedSeatWithoutTicket, ticketOnAvailableSeat);
            } else {
                log.info("Invariant audit (lookback={}d) passed cleanly (0 anomalies)", lookbackDays);
            }
        });
    }

    private long count(String sql, Object... args) {
        Long value = args.length == 0
                ? jdbcTemplate.queryForObject(sql, Long.class)
                : jdbcTemplate.queryForObject(sql, Long.class, args);
        return value == null ? 0L : value;
    }
}
