package com.dawn.booking.service;

import com.dawn.booking.model.Reservation;
import com.dawn.booking.repository.ReservationRepository;
import com.dawn.common.core.constant.ReservationStatus;
import com.dawn.common.core.scheduling.DistributedSchedulerLock;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.util.List;

/**
 * Releases PENDING holds whose window has passed.
 * <p>
 * Each reservation expires in its own transaction: previously the whole batch shared one, so a
 * single failure marked it rollback-only and undid every other expiry in the run. Concurrent
 * runs on several nodes are safe without row locks: the state machine turns a second expire into
 * a no-op and {@code @Version} rejects a racing write.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class ExpirationJob {

    private final ReservationRepository reservationRepository;
    private final ReservationLifecycleService lifecycleService;
    private final Clock clock;
    private final DistributedSchedulerLock schedulerLock;

    @Scheduled(fixedDelayString = "${app.expiration.scan-interval-ms:60000}")
    public void expirePendingReservations() {
        schedulerLock.executeIfAcquired("cineplex:reservation-expiration", this::expireBatch);
    }

    private void expireBatch() {
        List<Reservation> expired = reservationRepository
                .findTop200ByIsDeletedFalseAndReservationStatusAndExpiredAtBeforeOrderByExpiredAtAsc(
                        ReservationStatus.PENDING, clock.instant());
        if (expired.isEmpty()) {
            return;
        }
        log.debug("Expiring {} PENDING reservations", expired.size());
        for (Reservation reservation : expired) {
            try {
                lifecycleService.expire(reservation.getReservationCode());
            } catch (ObjectOptimisticLockingFailureException e) {
                log.debug("Reservation {} changed concurrently, skipping", reservation.getReservationCode());
            } catch (RuntimeException e) {
                log.error("Failed to expire reservation {}", reservation.getReservationCode(), e);
            }
        }
    }
}
