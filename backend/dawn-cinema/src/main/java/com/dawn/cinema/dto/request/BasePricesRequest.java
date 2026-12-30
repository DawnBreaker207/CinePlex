package com.dawn.cinema.dto.request;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.Map;

public record BasePricesRequest(
        @NotEmpty Map<String, @NotNull @DecimalMin("1000.00") BigDecimal> prices
) {
}
