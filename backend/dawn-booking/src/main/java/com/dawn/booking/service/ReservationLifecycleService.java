package com.dawn.booking.service;

import com.dawn.booking.dto.response.PaymentQuote;
import com.dawn.booking.dto.response.ReservationResponse;

import java.math.BigDecimal;

/**
 * Write side of an online reservation: PENDING (seat hold) → CONFIRMED | CANCELED | FAILED | EXPIRED.
 * <p>
 * Every transition commits its database changes atomically; Redis cleanup, seat broadcasts and
 * customer mails run only after the commit (see {@code AfterCommit}).
 */
public interface ReservationLifecycleService {

    /**
     * Prices the held seats server-side and freezes the amounts on the reservation row.
     * The payment module charges {@link PaymentQuote#finalAmount()}.
     */
    PaymentQuote quoteForPayment(String reservationCode, Long userId);

    /**
     * Turns a paid hold into a booking. Idempotent: an already confirmed reservation is returned as is.
     *
     * @param paidAmount amount the gateway captured; must equal the quoted total (null skips the check)
     * @throws com.dawn.booking.exception.BookingException with {@code permanent=true} when retrying cannot help
     */
    ReservationResponse confirm(String reservationCode, BigDecimal paidAmount);

    /** Customer abandons their own hold. Refuses (409) for a paid booking instead of silently ignoring it. */
    void cancelByCustomer(String reservationCode, Long userId);

    /** System release of an unpaid hold; no-op if the reservation already left PENDING. */
    void cancel(String reservationCode);

    void expire(String reservationCode);

    /** Payment could not be turned into a booking: release the hold and queue the captured money for refund. */
    void failAndRequestRefund(String reservationCode);

    void fail(String reservationCode);

    /**
     * Cancels a reservation whatever its state (admin action, canceled showtime).
     * A paid online booking also gets its seats/voucher released and a refund request queued.
     */
    void forceCancel(String reservationCode);

    /** Marks a canceled/failed reservation as REFUNDED once finance approves the payment refund. */
    void markRefunded(String reservationCode);
}
