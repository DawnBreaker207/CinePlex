package com.dawn.payment.dto.response;

/**
 * Outcome of applying one gateway callback (browser return or server-to-server IPN).
 *
 * @param reservationCode null when the callback could not be tied to a payment attempt
 */
public record CallbackResult(String reservationCode, Outcome outcome) {

    public enum Outcome {
        /** Money captured and accepted; the booking will be confirmed. */
        PAID,
        /** This attempt was already settled by an earlier callback. */
        ALREADY_PROCESSED,
        /** Gateway says not final yet. */
        PENDING,
        /** Declined / canceled by the customer; the seat hold stays so they can retry. */
        DECLINED,
        /** Money captured but the amount differs from what we charged: queued for refund. */
        AMOUNT_MISMATCH,
        /** Money captured on a reservation another attempt already paid: queued for refund. */
        DUPLICATE_PAYMENT,
        INVALID_SIGNATURE,
        UNKNOWN_TRANSACTION;

        /** True when the customer ends up with a booking (now or already). */
        public boolean isSuccess() {
            return this == PAID || this == ALREADY_PROCESSED;
        }
    }

    public static CallbackResult of(String reservationCode, Outcome outcome) {
        return new CallbackResult(reservationCode, outcome);
    }
}
