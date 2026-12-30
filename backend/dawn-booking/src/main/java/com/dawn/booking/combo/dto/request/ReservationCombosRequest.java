package com.dawn.booking.combo.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.util.List;

public record ReservationCombosRequest(
        @NotNull @Valid List<Item> items
) {
    public record Item(
            @NotNull Long comboId,
            @NotNull @Min(1) @Max(20) Integer quantity
    ) {
    }
}
