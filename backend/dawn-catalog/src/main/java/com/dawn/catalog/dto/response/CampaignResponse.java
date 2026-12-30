package com.dawn.catalog.dto.response;

import java.time.Instant;
import java.util.List;

public record CampaignResponse(
        Long id,
        String name,
        String description,
        Instant startsAt,
        Instant endsAt,
        Boolean active,
        Boolean liveNow,
        Integer perUserLimit,
        List<Long> articleIds,
        List<VoucherSummary> vouchers,
        Instant createdAt,
        Instant updatedAt
) {
    public record VoucherSummary(Long id, String code, String name, String status) {
    }
}
