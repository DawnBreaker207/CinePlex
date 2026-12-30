package com.dawn.booking.combo.dto.response;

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
