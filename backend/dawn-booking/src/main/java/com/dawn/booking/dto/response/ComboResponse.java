package com.dawn.booking.dto.response;

import java.math.BigDecimal;

public record ComboResponse(
        Long id,
        String code,
        String name,
        String description,
        BigDecimal price,
        Integer sortOrder
) {
}
