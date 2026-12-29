package com.dawn.web.job;

import com.dawn.common.core.scheduling.DistributedSchedulerLock;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.observation.annotation.Observed;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.concurrent.atomic.AtomicLong;

/**
 * Nightly financial and seat-inventory invariant audit reconciling
 * {@code reservation <-> ticket <-> seat_instance <-> payment}.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class InvariantAuditJob {

    private final JdbcTemplate jdbcTemplate;
    private final DistributedSchedulerLock schedulerLock;
    private final MeterRegistry meterRegistry;

    private final AtomicLong lastAnomalyCount = new AtomicLong(0);

    @Scheduled(cron = "${app.invariant-audit.cron:0 45 3 * * *}", zone = "${app.timezone:Asia/Ho_Chi_Minh}")
    @Observed(name = "cineplex.audit.invariant")
    public boolean runAudit() {
        return schedulerLock.executeIfAcquired("invariant-audit-job", () -> {
            long confirmedWithoutPayment = count(
                    """
                    SELECT COUNT(*) FROM reservation r
                    WHERE r.status = 'CONFIRMED' AND r.is_deleted = 0
                      AND NOT EXISTS (
                          SELECT 1 FROM payment p
                          WHERE p.reservation_code = r.reservation_code AND p.status = 'PAID'
                      )
                    """);

            long paidWithoutConfirmed = count(
                    """
                    SELECT COUNT(*) FROM payment p
                    JOIN reservation r ON r.reservation_code = p.reservation_code
                    WHERE p.status = 'PAID' AND r.status NOT IN ('CONFIRMED', 'REFUNDED')
                    """);

            long bookedSeatWithoutTicket = count(
                    """
                    SELECT COUNT(*) FROM seat_instance si
                    WHERE si.status = 'BOOKED'
                      AND NOT EXISTS (SELECT 1 FROM ticket t WHERE t.seat_instance_id = si.id)
                    """);

            long ticketOnAvailableSeat = count(
                    """
                    SELECT COUNT(*) FROM ticket t
                    JOIN seat_instance si ON si.id = t.seat_instance_id
                    WHERE si.status = 'AVAILABLE'
                    """);

            long total = confirmedWithoutPayment + paidWithoutConfirmed + bookedSeatWithoutTicket + ticketOnAvailableSeat;
            lastAnomalyCount.set(total);
            meterRegistry.gauge("cineplex.invariant.anomalies", lastAnomalyCount);

            if (total > 0) {
                log.error("Invariant audit detected {} anomaly(ies): confirmedNoPay={}, paidNotConfirmed={}, bookedNoTicket={}, ticketOnAvailable={}",
                        total, confirmedWithoutPayment, paidWithoutConfirmed, bookedSeatWithoutTicket, ticketOnAvailableSeat);
            } else {
                log.info("Invariant audit passed cleanly (0 anomalies)");
            }
        });
    }

    private long count(String sql) {
        Long value = jdbcTemplate.queryForObject(sql, Long.class);
        return value == null ? 0L : value;
    }
}
