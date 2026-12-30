package com.dawn.booking.helper;

import com.dawn.booking.dto.response.ReservationResponse;
import com.dawn.booking.dto.response.UserReservationResponse;
import com.dawn.booking.model.Reservation;
import com.dawn.booking.model.ReservationChannel;
import com.dawn.catalog.api.CatalogModuleApi;
import com.dawn.catalog.dto.response.MovieResponse;
import com.dawn.cinema.api.CinemaModuleApi;
import com.dawn.cinema.dto.response.SeatResponse;
import com.dawn.cinema.dto.response.ShowtimeResponse;
import com.dawn.common.core.dto.response.ResponsePage;
import com.dawn.identity.api.IdentityModuleApi;
import com.dawn.identity.dto.response.UserResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Turns reservation rows into API views by joining data owned by other modules
 * (showtime/seats from cinema, user from identity, movie from catalog).
 * Page variants batch every lookup: one call per module, never one per row.
 */
@Component
@RequiredArgsConstructor
public class ReservationViewAssembler {

    static final String WALK_IN_CUSTOMER = "Walk-in customer";

    private final CinemaModuleApi cinemaApi;
    private final IdentityModuleApi identityApi;
    private final CatalogModuleApi catalogApi;

    public ReservationResponse toResponse(Reservation reservation) {
        ShowtimeResponse showtime = cinemaApi.findShowtimeById(reservation.getShowtimeId());
        List<SeatResponse> seats = cinemaApi.findSeatsByReservationId(reservation.getId());
        return toResponse(reservation, showtime, seats);
    }

    /** For callers that already loaded showtime and seats (confirm, check-in, counter sale). */
    public ReservationResponse toResponse(Reservation reservation, ShowtimeResponse showtime, List<SeatResponse> seats) {
        UserResponse owner = reservation.getChannel() == ReservationChannel.COUNTER
                ? counterCustomer(reservation)
                : identityApi.findUserById(reservation.getUserId());
        return ReservationMappingHelper.map(reservation, owner, showtime, seats);
    }

    public ResponsePage<ReservationResponse> toAdminPage(Page<Reservation> page) {
        if (page.isEmpty()) {
            return ResponsePage.of(page.map(r -> (ReservationResponse) null));
        }
        List<Reservation> rows = page.getContent();
        Map<Long, ShowtimeResponse> showtimes = showtimesOf(rows);
        Map<Long, List<SeatResponse>> seats = seatsOf(rows);
        Map<Long, UserResponse> users = identityApi
                .findUsersByIds(rows.stream().map(Reservation::getUserId).distinct().toList())
                .stream()
                .collect(Collectors.toMap(UserResponse::getUserId, Function.identity(), (a, b) -> a));

        return ResponsePage.of(page.map(r -> ReservationMappingHelper.map(
                r,
                r.getChannel() == ReservationChannel.COUNTER ? counterCustomer(r) : users.get(r.getUserId()),
                showtimes.get(r.getShowtimeId()),
                seats.getOrDefault(r.getId(), List.of()))));
    }

    public ResponsePage<UserReservationResponse> toCustomerPage(Page<Reservation> page) {
        if (page.isEmpty()) {
            return ResponsePage.of(page.map(r -> (UserReservationResponse) null));
        }
        List<Reservation> rows = page.getContent();
        Map<Long, ShowtimeResponse> showtimes = showtimesOf(rows);
        Map<Long, List<SeatResponse>> seats = seatsOf(rows);
        Map<Long, MovieResponse> movies = catalogApi
                .findMoviesByIds(showtimes.values().stream().map(ShowtimeResponse::getMovieId).distinct().toList())
                .stream()
                .collect(Collectors.toMap(MovieResponse::getId, Function.identity(), (a, b) -> a));

        return ResponsePage.of(page.map(r -> {
            ShowtimeResponse showtime = showtimes.get(r.getShowtimeId());
            MovieResponse movie = showtime != null ? movies.get(showtime.getMovieId()) : null;
            return ReservationMappingHelper.toUserResponse(r, movie, showtime, seats.getOrDefault(r.getId(), List.of()));
        }));
    }

    private Map<Long, ShowtimeResponse> showtimesOf(List<Reservation> rows) {
        return cinemaApi.findShowtimesByIds(rows.stream().map(Reservation::getShowtimeId).distinct().toList())
                .stream()
                .collect(Collectors.toMap(ShowtimeResponse::getId, Function.identity(), (a, b) -> a));
    }

    private Map<Long, List<SeatResponse>> seatsOf(List<Reservation> rows) {
        return cinemaApi.findSeatsByReservationIds(rows.stream().map(Reservation::getId).toList())
                .stream()
                .filter(s -> s.getReservationId() != null)
                .collect(Collectors.groupingBy(SeatResponse::getReservationId));
    }

    private static UserResponse counterCustomer(Reservation reservation) {
        String name = reservation.getCustomerName();
        return UserResponse.builder()
                .userId(reservation.getUserId())
                .username(name != null && !name.isBlank() ? name : WALK_IN_CUSTOMER)
                .phone(reservation.getCustomerPhone())
                .build();
    }
}
