package com.dawn.booking.service;

import com.dawn.booking.dto.response.ReservationResponse;

import java.time.Duration;

public interface CheckInService {

    /** Gate opens this long before the showtime starts. */
    Duration OPENS_BEFORE_START = Duration.ofMinutes(30);

    /** Gate closes this long after the showtime started. */
    Duration CLOSES_AFTER_START = Duration.ofMinutes(20);

    /** Single-use entry: a confirmed booking, inside the entry window, not yet checked in. */
    ReservationResponse checkIn(String reservationCode);
}
