package com.dawn.booking.combo.dto.response;

import java.math.BigDecimal;
import java.time.Instant;

public record AdminComboResponse(
        Long id,
        String code,
        String name,
        String description,
        BigDecimal price,
        Integer sortOrder,
        Boolean isActive,
        Instant createdAt,
        Instant updatedAt
) {
}
