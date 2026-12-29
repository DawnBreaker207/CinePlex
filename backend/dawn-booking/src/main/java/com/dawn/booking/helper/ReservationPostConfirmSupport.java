package com.dawn.booking.helper;

import com.dawn.booking.combo.repository.ReservationComboRepository;
import com.dawn.booking.dto.response.ReservationResponse;
import com.dawn.booking.model.Reservation;
import com.dawn.booking.service.LoyaltyService;
import com.dawn.booking.service.TicketService;
import com.dawn.cinema.dto.response.SeatResponse;
import com.dawn.cinema.dto.response.ShowtimeResponse;
import com.dawn.common.core.constant.Constants;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

@Component
@RequiredArgsConstructor
public class ReservationPostConfirmSupport {

    private final TicketService ticketService;
    private final ReservationComboRepository comboRepository;
    private final LoyaltyService loyaltyService;
    private final ReservationViewAssembler assembler;
    private final ReservationNotificationHelper notifications;

    public BigDecimal sumComboSubtotal(Long reservationId) {
        return reservationId != null
                ? Optional.ofNullable(comboRepository.sumSubtotalByReservationId(reservationId)).orElse(BigDecimal.ZERO)
                : BigDecimal.ZERO;
    }

    public ReservationResponse finalizeConfirmed(
            Reservation confirmed,
            ShowtimeResponse showtime,
            List<SeatResponse> seats,
            List<Long> seatIds
    ) {
        ticketService.createTickets(confirmed, seats);
        loyaltyService.earnForReservation(confirmed.getUserId(), confirmed.getTotalAmount(), confirmed.getReservationCode());
        notifications.seatsChangedAfterCommit(
                showtime.getId(), confirmed.getUserId(), seatIds, Constants.SSE_SEAT_BOOKED);
        notifications.bookingCompletedAfterCommit(confirmed, showtime, seats);
        return assembler.toResponse(confirmed, showtime, seats);
    }

    public ReservationResponse toResponse(Reservation reservation) {
        return assembler.toResponse(reservation);
    }

    public ReservationResponse toResponse(Reservation reservation, ShowtimeResponse showtime, List<SeatResponse> seats) {
        return assembler.toResponse(reservation, showtime, seats);
    }
}
