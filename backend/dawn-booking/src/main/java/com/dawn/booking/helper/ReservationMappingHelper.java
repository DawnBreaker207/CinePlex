package com.dawn.booking.helper;

import com.dawn.booking.dto.response.*;
import com.dawn.booking.model.Reservation;
import com.dawn.catalog.dto.response.MovieResponse;
import com.dawn.cinema.dto.response.SeatResponse;
import com.dawn.cinema.dto.response.ShowtimeResponse;
import com.dawn.identity.dto.response.UserResponse;
import com.dawn.common.core.constant.ReservationStatus;

import java.util.List;

public interface ReservationMappingHelper {

    static ReservationResponse map(final Reservation reservation, final UserResponse user, final ShowtimeResponse showtime,  final List<SeatResponse> seats) {
        return
                ReservationResponse
                        .builder()
                        .reservationCode(reservation.getReservationCode())
                        .user(user)
                        .showtime(showtime)
                        .reservationStatus(reservation.getReservationStatus())
                        .totalAmount(reservation.getTotalAmount())
                        .seats(seats
                                .stream()
                                .map(SeatResponse::getSeatNumber)
                                .toList())
                        .isDeleted(reservation.getIsDeleted())
                        .isPaid(ReservationStatus.CONFIRMED.equals(reservation.getReservationStatus()) || ReservationStatus.REFUNDED.equals(reservation.getReservationStatus()))
                        .checkedIn(reservation.getCheckedIn())
                        .checkedInAt(reservation.getCheckedInAt())
                        .collectedAt(reservation.getCollectedAt())
                        .comboAmount(reservation.getComboAmount())
                        .channel(reservation.getChannel() != null ? reservation.getChannel().name() : null)
                        .createdAt(reservation.getCreatedAt())
                        .updatedAt(reservation.getUpdatedAt())
                        .build();

    }

    static UserReservationResponse toUserResponse(
            final Reservation reservation,
            final MovieResponse movie,
            final ShowtimeResponse showtime,
            final List<SeatResponse> seats) {
        // Movie/showtime may have been deleted since the booking: degrade to blanks, never NPE.
        return UserReservationResponse.builder()
                .reservationCode(reservation.getReservationCode())
                .movieTitle(movie != null ? movie.getTitle() : null)
                .moviePoster(movie != null ? movie.getPoster() : null)
                .showtime(showtime != null ? showtime.getId() : null)
                .date(showtime != null ? showtime.getShowDate() : null)
                .time(showtime != null ? showtime.getShowTime() : null)
                .theater(showtime != null ? showtime.getTheaterName() : null)
                .seats(seats
                        .stream()
                        .map(SeatResponse::getSeatNumber)
                        .toList())
                .amount(reservation.getTotalAmount().intValue())
                .build();
    }

}
