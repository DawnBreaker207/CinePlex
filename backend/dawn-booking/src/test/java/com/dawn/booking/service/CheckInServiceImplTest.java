package com.dawn.booking.service;

import com.dawn.booking.helper.ReservationViewAssembler;
import com.dawn.booking.model.Reservation;
import com.dawn.booking.repository.ReservationRepository;
import com.dawn.booking.service.impl.CheckInServiceImpl;
import com.dawn.cinema.api.CinemaModuleApi;
import com.dawn.cinema.dto.response.ShowtimeResponse;
import com.dawn.common.core.constant.ErrorCode;
import com.dawn.common.core.constant.ReservationStatus;
import com.dawn.common.core.exception.ApiException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.time.Clock;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CheckInServiceImplTest {

    @Mock
    ReservationRepository reservationRepository;
    @Mock
    CinemaModuleApi cinemaApi;
    @Mock
    ReservationViewAssembler assembler;
    @Mock
    Clock clock;

    @InjectMocks
    CheckInServiceImpl service;

    @Test
    void canceledShowtime_rejectsCheckIn() {
        Reservation reservation = Reservation.builder()
                .reservationCode("CP-1")
                .showtimeId(10L)
                .reservationStatus(ReservationStatus.CONFIRMED)
                .checkedIn(false)
                .build();
        when(reservationRepository.findByReservationCode("CP-1")).thenReturn(Optional.of(reservation));
        when(cinemaApi.findShowtimeById(10L))
                .thenReturn(ShowtimeResponse.builder().status("CANCELED").build());

        assertThatThrownBy(() -> service.checkIn("CP-1"))
                .isInstanceOf(ApiException.class)
                .hasMessage(ErrorCode.SHOWTIME_CANCELED.format());
        verify(reservationRepository, never()).saveAndFlush(any());
        verifyNoInteractions(assembler);
    }
}
