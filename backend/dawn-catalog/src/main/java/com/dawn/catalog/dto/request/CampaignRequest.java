package com.dawn.catalog.dto.request;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;

public record CampaignRequest(
        @NotBlank @Size(max = 255) String name,
        String description,
        @NotNull Instant startsAt,
        @NotNull Instant endsAt,
        Boolean active,
        @Min(1) Integer perUserLimit
) {
}
