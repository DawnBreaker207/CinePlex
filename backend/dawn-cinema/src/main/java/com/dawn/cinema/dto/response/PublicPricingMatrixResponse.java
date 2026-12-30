package com.dawn.cinema.dto.response;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

public record PublicPricingMatrixResponse(
        Map<String, BigDecimal> basePrices,
        List<PricingQuoteResponse.RuleResponse> activeRules,
        List<MatrixRow> rows
) {
    public record MatrixRow(
            String seatType,
            BigDecimal weekday2d,
            BigDecimal weekdayPrime2d,
            BigDecimal weekend2d,
            BigDecimal weekendPrime2d
    ) {}
}
