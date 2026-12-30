package com.dawn.booking.combo.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

public record CounterComboOrderRequest(
        @NotEmpty @Valid List<Item> items,
        @NotBlank @Pattern(regexp = "(?i)^(CASH|CARD|TRANSFER|VIETQR)$", message = "Unsupported payment method") @Size(max = 20) String payMethod,
        @Size(max = 120) String customerName,
        @Size(max = 20) String reservationCode
) {
    public record Item(
            @NotNull Long comboId,
            @NotNull @Min(1) @Max(20) Integer quantity
    ) {
    }
}
