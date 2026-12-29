package com.dawn.cinema.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;

public record PricingRuleRequest(
        @NotBlank @Size(max = 255) String name,
        @Min(1) @Max(7) Integer dayOfWeek,
        LocalTime startTime,
        LocalTime endTime,
        LocalDate specificDate,
        @NotBlank @Pattern(regexp = "(?i)^(PERCENT|FIXED)$") String adjustKind,
        @NotNull BigDecimal adjustValue,
        @Min(0) @Max(10000) Integer priority,
        Boolean active
) {
}
