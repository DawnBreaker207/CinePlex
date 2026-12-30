package com.dawn.booking.combo.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record ComboOrderResponse(
        String orderCode,
        String reservationCode,
        String soldChannel,
        String status,
        String payMethod,
        String customerName,
        BigDecimal totalAmount,
        Instant collectedAt,
        Instant createdAt,
        List<Item> items
) {
    public record Item(
            Long comboId,
            String code,
            String name,
            int quantity,
            BigDecimal unitPrice,
            BigDecimal subtotal
    ) {
    }
}
