package com.dawn.payment.dto.response;

import java.math.BigDecimal;
import java.time.Instant;

public record PaymentTransactionDto(
        String txnRef,
        String reservationCode,
        BigDecimal amount,
        String method,
        String status,
        Instant paidAt,
        Instant createdAt
) {
}
