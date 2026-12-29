package com.dawn.booking.service;

import com.dawn.booking.api.PaymentAttemptGuard;
import com.dawn.booking.dto.response.ReservationDetailResponse;
import com.dawn.booking.dto.response.ReservationRedisDTO;
import com.dawn.booking.exception.BookingException;
import com.dawn.common.core.constant.ErrorCode;
import com.dawn.common.core.constant.RabbitMQConstants;
import com.dawn.common.core.constant.ReservationStatus;
import com.dawn.common.core.dto.event.PaymentCompletedEvent;
import com.dawn.common.core.dto.event.PaymentFailedEvent;
import com.dawn.common.core.exception.wrapper.ReservationExpiredException;
import com.dawn.common.core.exception.wrapper.SeatUnavailableException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Turns payment outcomes into reservation transitions.
 * <p>
 * After a failure the listener must decide between three outcomes, and getting it wrong is
 * costly in every direction:
 * <ul>
 *   <li>already CONFIRMED (duplicate / racing event) → acknowledge, touch nothing;</li>
 *   <li>can never succeed → release the hold, queue a refund, acknowledge
 *       (rethrowing would redeliver forever);</li>
 *   <li>transient (DB/Redis hiccup, lock contention) → rethrow so the broker redelivers.</li>
 * </ul>
 */
@Component
@Slf4j
@RequiredArgsConstructor
public class PaymentCompletedListener {

    private static final Set<ReservationStatus> TERMINAL = EnumSet.of(
            ReservationStatus.EXPIRED, ReservationStatus.CANCELED, ReservationStatus.FAILED, ReservationStatus.REFUNDED);

    private final ReservationLifecycleService lifecycleService;
    private final ReservationQueryService queryService;
    private final ReservationRedisService reservationRedisService;
    private final PaymentAttemptGuard paymentAttemptGuard;

    @RabbitListener(queues = RabbitMQConstants.QUEUE_BOOKING_PAYMENT_COMPLETED,
            containerFactory = "paymentListenerContainerFactory")
    public void onPaymentCompleted(PaymentCompletedEvent event) {
        String code = event.reservationCode();
        log.debug("PaymentCompletedEvent {} for reservation {}", event.eventId(), code);
        try {
            reconcilePaidSeats(event);
            lifecycleService.confirm(code, event.amount());
        } catch (RuntimeException e) {
            Optional<ReservationStatus> status = currentStatus(code);
            if (status.filter(s -> s == ReservationStatus.CONFIRMED).isPresent()) {
                log.info("Reservation {} is already confirmed, acknowledging duplicate payment event", code);
                return;
            }
            if (isPermanent(status, e)) {
                log.warn("Payment for reservation {} cannot be turned into a booking: {}", code, e.getMessage());
                lifecycleService.failAndRequestRefund(code);
                return;
            }
            log.error("Transient failure confirming reservation {}, will be redelivered: {}", code, e.getMessage());
            throw e;
        }
    }

    @RabbitListener(queues = RabbitMQConstants.QUEUE_BOOKING_PAYMENT_FAILED,
            containerFactory = "paymentListenerContainerFactory")
    public void onPaymentFailed(PaymentFailedEvent event) {
        log.debug("PaymentFailedEvent for reservation {}: {}", event.reservationCode(), event.reason());
        if (paymentAttemptGuard.hasPendingOrPaidAttempt(event.reservationCode())) {
            log.info("A newer pending or paid payment attempt exists for {}; skipping stale failure",
                    event.reservationCode());
            return;
        }
        // fail() is a no-op for a reservation that already left PENDING.
        lifecycleService.fail(event.reservationCode());
    }

    /** The seats paid for must still be the seats held; a change in between is unrecoverable. */
    private void reconcilePaidSeats(PaymentCompletedEvent event) {
        List<Long> paidSeats = event.seatIds();
        if (paidSeats == null || paidSeats.isEmpty()) {
            return;
        }
        ReservationRedisDTO hold;
        try {
            hold = reservationRedisService.getReservationSession(event.reservationCode());
        } catch (ReservationExpiredException e) {
            throw BookingException.permanent(ErrorCode.PAYMENT_SEAT_MISMATCH, HttpStatus.CONFLICT);
        }
        List<Long> heldSeats = hold.getSeatsIds() != null ? hold.getSeatsIds() : List.of();
        if (!new HashSet<>(paidSeats).equals(new HashSet<>(heldSeats))) {
            log.warn("Seat mismatch for {}: paid={}, held={}", event.reservationCode(), paidSeats, heldSeats);
            throw BookingException.permanent(ErrorCode.PAYMENT_SEAT_MISMATCH, HttpStatus.CONFLICT);
        }
    }

    private Optional<ReservationStatus> currentStatus(String code) {
        return queryService.findDetailByCode(code).map(ReservationDetailResponse::getReservationStatus);
    }

    private static boolean isPermanent(Optional<ReservationStatus> status, RuntimeException e) {
        if (status.filter(TERMINAL::contains).isPresent()) {
            return true;
        }
        if (e instanceof BookingException booking) {
            return booking.isPermanent();
        }
        // Hold gone or seats taken by someone else: no retry brings them back.
        return e instanceof ReservationExpiredException || e instanceof SeatUnavailableException;
    }
}
