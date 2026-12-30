package com.dawn.cinema.api;

public interface ShowtimeReservationGuard {
    boolean hasPendingOrConfirmedReservations(Long showtimeId);
}
