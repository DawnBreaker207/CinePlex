package com.dawn.cinema.dto.response;

import com.dawn.cinema.service.PricingPolicyEngine;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

public record PricingQuoteResponse(
        Long showtimeId,
        LocalDate showDate,
        LocalTime showTime,
        List<PricingPolicyEngine.SeatQuote> quotes
) {
    public record RuleResponse(
            Long id,
            String name,
            Integer dayOfWeek,
            LocalTime startTime,
            LocalTime endTime,
            LocalDate specificDate,
            String adjustKind,
            BigDecimal adjustValue,
            Integer priority,
            Boolean active
    ) {
    }
}
