package com.dawn.booking.service.impl;

import com.dawn.booking.dto.response.ReservationResponse;
import com.dawn.booking.helper.ReservationViewAssembler;
import com.dawn.booking.model.Reservation;
import com.dawn.booking.repository.ReservationRepository;
import com.dawn.booking.service.CheckInService;
import com.dawn.cinema.api.CinemaModuleApi;
import com.dawn.cinema.dto.response.ShowtimeResponse;
import com.dawn.common.core.annotation.AuditLog;
import com.dawn.common.core.constant.ErrorCode;
import com.dawn.common.core.constant.LogConstant;
import com.dawn.common.core.constant.ReservationStatus;
import com.dawn.common.core.constant.ShowtimeStatus;
import com.dawn.common.core.exception.ApiException;
import com.dawn.common.core.exception.wrapper.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
@Slf4j
public class CheckInServiceImpl implements CheckInService {

    private final ReservationRepository reservationRepository;
    private final CinemaModuleApi cinemaApi;
    private final ReservationViewAssembler assembler;
    private final Clock clock;

    @Override
    @Transactional
    @AuditLog(action = LogConstant.Action.CHECK_IN, entity = LogConstant.Entity.RESERVATION,
            entityId = "#reservationCode", metadata = "'CHECKIN'")
    public ReservationResponse checkIn(String reservationCode) {
        Reservation reservation = reservationRepository.findByReservationCode(reservationCode)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.RESERVATION_NOT_FOUND.format()));
        if (reservation.getReservationStatus() != ReservationStatus.CONFIRMED) {
            throw new ApiException(HttpStatus.CONFLICT, ErrorCode.RESERVATION_INVALID_STATUS.format());
        }
        if (Boolean.TRUE.equals(reservation.getCheckedIn())) {
            throw new ApiException(HttpStatus.CONFLICT, ErrorCode.RESERVATION_ALREADY_CHECKED_IN.format());
        }

        // Fail closed: without a showtime there is no entry window, so there is no entry.
        ShowtimeResponse showtime = cinemaApi.findShowtimeById(reservation.getShowtimeId());
        if (ShowtimeStatus.CANCELED.name().equals(showtime.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, ErrorCode.SHOWTIME_CANCELED.format());
        }
        LocalDateTime start = LocalDateTime.of(showtime.getShowDate(), showtime.getShowTime());
        LocalDateTime now = LocalDateTime.now(clock);
        if (now.isBefore(start.minus(OPENS_BEFORE_START))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, ErrorCode.RESERVATION_CHECKIN_TOO_EARLY.format());
        }
        if (now.isAfter(start.plus(CLOSES_AFTER_START))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, ErrorCode.RESERVATION_CHECKIN_EXPIRED.format());
        }

        reservation.setCheckedIn(true);
        reservation.setCheckedInAt(clock.instant());
        // @Version makes a second concurrent scan of the same ticket fail instead of passing twice.
        Reservation saved = reservationRepository.saveAndFlush(reservation);
        log.info("Checked in reservation {}", reservationCode);
        return assembler.toResponse(saved, showtime, cinemaApi.findSeatsByReservationId(saved.getId()));
    }
}
