package com.dawn.booking.combo.dto.response;

import java.math.BigDecimal;
import java.util.List;

public record ReservationComboSummary(
        String reservationCode,
        BigDecimal comboAmount,
        List<Item> items
) {
    public record Item(
            Long comboId,
            String code,
            String name,
            Integer quantity,
            BigDecimal unitPrice,
            BigDecimal subtotal
    ) {
    }
}
