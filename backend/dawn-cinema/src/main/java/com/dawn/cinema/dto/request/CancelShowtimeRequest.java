package com.dawn.cinema.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CancelShowtimeRequest(
        @NotBlank(message = "Lý do bất khả kháng là bắt buộc")
        @Size(min = 3, max = 255) String reason
) {
}
