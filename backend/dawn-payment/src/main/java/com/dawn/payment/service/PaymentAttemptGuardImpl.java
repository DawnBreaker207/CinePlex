package com.dawn.payment.service;

import com.dawn.booking.api.PaymentAttemptGuard;
import com.dawn.common.core.constant.PaymentStatus;
import com.dawn.payment.repository.PaymentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class PaymentAttemptGuardImpl implements PaymentAttemptGuard {
    private final PaymentRepository paymentRepository;

    @Override
    public boolean hasPendingOrPaidAttempt(String reservationCode) {
        return paymentRepository.findFirstByReservationIdOrderByCreatedAtDesc(reservationCode)
                .map(payment -> payment.getStatus() == PaymentStatus.PENDING
                        || payment.getStatus() == PaymentStatus.PAID)
                .orElse(false);
    }
}
