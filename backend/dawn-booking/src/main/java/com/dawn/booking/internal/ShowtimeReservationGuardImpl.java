package com.dawn.booking.internal;

import com.dawn.cinema.api.ShowtimeReservationGuard;
import com.dawn.booking.repository.ReservationRepository;
import com.dawn.common.core.constant.ReservationStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class ShowtimeReservationGuardImpl implements ShowtimeReservationGuard {
    private static final List<ReservationStatus> BLOCKING_STATUSES =
            List.of(ReservationStatus.PENDING, ReservationStatus.CONFIRMED);

    private final ReservationRepository reservationRepository;

    @Override
    public boolean hasPendingOrConfirmedReservations(Long showtimeId) {
        return reservationRepository.existsByShowtimeIdAndReservationStatusIn(showtimeId, BLOCKING_STATUSES);
    }
}
