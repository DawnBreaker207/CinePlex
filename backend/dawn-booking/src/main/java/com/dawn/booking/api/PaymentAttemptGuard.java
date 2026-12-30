package com.dawn.booking.api;

public interface PaymentAttemptGuard {
    boolean hasPendingOrPaidAttempt(String reservationCode);
}
