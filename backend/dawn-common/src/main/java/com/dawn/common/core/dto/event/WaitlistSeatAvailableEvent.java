package com.dawn.common.core.dto.event;

import lombok.Builder;

import java.io.Serializable;

@Builder
public record WaitlistSeatAvailableEvent(
        Long waitlistId,
        String to,
        Long showtimeId,
        String movieTitle,
        String showtimeInfo,
        int seatsFreed
) implements Serializable {
}
