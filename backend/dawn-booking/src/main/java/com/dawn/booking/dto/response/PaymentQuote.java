package com.dawn.booking.dto.response;

import lombok.Builder;

import java.math.BigDecimal;
import java.util.List;

/**
 * Server-side price of a held reservation, frozen onto the reservation row when the customer
 * starts paying. The payment module charges {@code finalAmount}; confirmation later checks the
 * captured amount against it. The client never supplies an amount.
 */
@Builder
public record PaymentQuote(
        Long reservationId,
        String reservationCode,
        Long userId,
        List<Long> seatIds,
        BigDecimal originalAmount,
        BigDecimal discountAmount,
        BigDecimal finalAmount,
        String voucherCode
) {
}
