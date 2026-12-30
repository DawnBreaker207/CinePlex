package com.dawn.booking.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record BoxOfficeDayResponse(
        LocalDate date,
        int counterTicketOrders,
        BigDecimal counterTicketRevenue,
        int onlineOrdersCollected,
        int counterComboOrders,
        BigDecimal counterComboRevenue,
        BigDecimal totalCounterRevenue,
        List<Entry> recentEntries
) {
    public record Entry(
            String type,
            String code,
            String customerName,
            String status,
            BigDecimal amount,
            Instant timestamp
    ) {
    }
}
