package com.dawn.booking.helper;

import com.dawn.booking.dto.response.SseDTO;
import com.dawn.booking.model.Reservation;
import com.dawn.booking.service.ReservationRedisService;
import com.dawn.catalog.api.CatalogModuleApi;
import com.dawn.catalog.dto.response.MovieResponse;
import com.dawn.cinema.api.CinemaModuleApi;
import com.dawn.cinema.dto.response.SeatResponse;
import com.dawn.cinema.dto.response.ShowtimeResponse;
import com.dawn.common.core.constant.Constants;
import com.dawn.common.core.constant.RabbitMQConstants;
import com.dawn.common.core.dto.event.BookingCompleteEvent;
import com.dawn.common.core.dto.event.RefundRequestedEvent;
import com.dawn.common.core.dto.event.ShowtimeCanceledMailEvent;
import com.dawn.common.core.outbox.Outbox;
import com.dawn.common.core.outbox.OutboxRepository;
import com.dawn.common.core.utils.AfterCommit;
import com.dawn.identity.api.IdentityModuleApi;
import com.dawn.identity.dto.response.UserResponse;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Everything a reservation tells the outside world: outbox events (mail, dashboard, refund
 * requests) and realtime seat broadcasts.
 * <p>
 * Two kinds of output, two rules:
 * <ul>
 *   <li>{@link #requestRefund} is part of the business change and must commit with it, so it
 *       writes to the outbox in the caller's transaction and lets failures propagate.</li>
 *   <li>Customer mails and seat broadcasts are best effort and must only describe committed
 *       state, so the {@code *AfterCommit} methods run them once the transaction has committed.</li>
 * </ul>
 */
@Slf4j
@Component
public class ReservationNotificationHelper {

    private static final String AGGREGATE_BOOKING = "booking";
    private static final DateTimeFormatter DISPLAY_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");

    private final OutboxRepository outboxRepository;
    private final ObjectMapper objectMapper;
    private final CatalogModuleApi catalogApi;
    private final CinemaModuleApi cinemaApi;
    private final IdentityModuleApi identityApi;
    private final ReservationRedisService reservationRedisService;
    private final Clock clock;
    private final TransactionTemplate newTransaction;

    public ReservationNotificationHelper(OutboxRepository outboxRepository, ObjectMapper objectMapper,
                                         CatalogModuleApi catalogApi, CinemaModuleApi cinemaApi,
                                         IdentityModuleApi identityApi, ReservationRedisService reservationRedisService,
                                         Clock clock, PlatformTransactionManager transactionManager) {
        this.outboxRepository = outboxRepository;
        this.objectMapper = objectMapper;
        this.catalogApi = catalogApi;
        this.cinemaApi = cinemaApi;
        this.identityApi = identityApi;
        this.reservationRedisService = reservationRedisService;
        this.clock = clock;
        this.newTransaction = new TransactionTemplate(transactionManager);
        this.newTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    // ---------------------------------------------------------------- transactional (commit with caller)

    /** Asks the payment module to move the captured payment into the refund queue. */
    public void requestRefund(String reservationCode) {
        if (outboxRepository.existsByEventTypeAndAggregateId("REFUND_REQUESTED", reservationCode)) {
            return;
        }
        enqueue(RabbitMQConstants.EXCHANGE_PAYMENT, RabbitMQConstants.RK_PAYMENT_REFUND_REQUESTED,
                "REFUND_REQUESTED", reservationCode,
                RefundRequestedEvent.builder().reservationCode(reservationCode).build());
    }

    // ---------------------------------------------------------------- best effort, after commit

    public void bookingCompletedAfterCommit(Reservation reservation, ShowtimeResponse showtime, List<SeatResponse> seats) {
        AfterCommit.run("booking mail " + reservation.getReservationCode(),
                () -> newTransaction.executeWithoutResult(s -> enqueueBookingCompleted(reservation, showtime, seats)));
    }

    /** Live-refreshes the admin dashboard (no customer mail, e.g. for counter sales). */
    public void dashboardRefreshAfterCommit(String reservationCode) {
        AfterCommit.run("dashboard refresh " + reservationCode,
                () -> newTransaction.executeWithoutResult(s -> enqueueDashboardRefresh(reservationCode)));
    }

    public void showtimeCanceledAfterCommit(Reservation reservation, String movieTitle, String showtimeInfo) {
        AfterCommit.run("showtime-canceled mail " + reservation.getReservationCode(),
                () -> newTransaction.executeWithoutResult(s -> enqueueShowtimeCanceled(reservation, movieTitle, showtimeInfo)));
    }

    public void seatsChangedAfterCommit(Long showtimeId, Long userId, List<Long> seatIds, String event) {
        AfterCommit.run("seat broadcast " + event + " showtime " + showtimeId,
                () -> broadcastSeats(showtimeId, userId, event, seatIds));
    }

    /** Publishes a seat-state snapshot and the IDs changed by the event. */
    public void broadcastSeats(Long showtimeId, Long userId, String event) {
        broadcastSeats(showtimeId, userId, event, null);
    }

    private void broadcastSeats(Long showtimeId, Long userId, String event, List<Long> changedSeatIds) {
        List<Long> showtimeSeatIds = cinemaApi.findSeatsByShowtime(showtimeId).stream().map(SeatResponse::getId).toList();
        List<SseDTO> seatReservations = reservationRedisService.getLockedSeatsByShowtime(showtimeId, showtimeSeatIds);
        List<Long> seatIds = changedSeatIds != null
                ? List.copyOf(changedSeatIds)
                : seatReservations.stream().map(SseDTO::getSeatId).toList();
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put(Constants.SSE_FIELD_EVENT, event);
        payload.put(Constants.SSE_FIELD_SHOWTIME_ID, showtimeId);
        payload.put(Constants.SSE_FIELD_SEAT_IDS, seatIds);
        payload.put(Constants.SSE_FIELD_SEAT_RESERVATIONS, seatReservations);
        if (userId != null) {
            payload.put(Constants.SSE_FIELD_ACTOR_USER_ID, userId);
        }
        reservationRedisService.publishSeatEvent(showtimeId, payload);
    }

    // ---------------------------------------------------------------- internals

    private void enqueueBookingCompleted(Reservation reservation, ShowtimeResponse showtime, List<SeatResponse> seats) {
        UserResponse user = identityApi.findUserById(reservation.getUserId());
        MovieResponse movie = catalogApi.findMovieById(showtime.getMovieId());
        BookingCompleteEvent event = BookingCompleteEvent.builder()
                .to(user.getEmail())
                .name(user.getUsername())
                .reservationCode(reservation.getReservationCode())
                .movieName(movie.getTitle())
                .theaterName(showtime.getTheaterName())
                .showtimeSession(LocalDateTime.of(showtime.getShowDate(), showtime.getShowTime()).format(DISPLAY_FORMAT))
                .seats(seats.stream().map(SeatResponse::getSeatNumber).collect(Collectors.joining(",")))
                .paymentTime(LocalDateTime.ofInstant(clock.instant(), clock.getZone()).format(DISPLAY_FORMAT))
                .total(reservation.getTotalAmount().toString())
                .build();
        enqueue(RabbitMQConstants.EXCHANGE_NOTIFICATION, RabbitMQConstants.RK_NOTIFICATION_RESERVATION_COMPLETED,
                "BOOKING_COMPLETED", reservation.getReservationCode(), event);
        enqueueDashboardRefresh(reservation.getReservationCode());
    }

    private void enqueueDashboardRefresh(String reservationCode) {
        enqueue(RabbitMQConstants.EXCHANGE_NOTIFICATION, RabbitMQConstants.RK_DASHBOARD_REFRESH,
                "DASHBOARD_REFRESH", reservationCode,
                Collections.singletonMap(Constants.SSE_FIELD_ACTION, "REFRESH"));
    }

    private void enqueueShowtimeCanceled(Reservation reservation, String movieTitle, String showtimeInfo) {
        UserResponse user = identityApi.findUserById(reservation.getUserId());
        ShowtimeCanceledMailEvent event = ShowtimeCanceledMailEvent.builder()
                .to(user.getEmail())
                .movieTitle(movieTitle)
                .showtimeInfo(showtimeInfo)
                .reservationCode(reservation.getReservationCode())
                .wasPaid(Boolean.TRUE.equals(reservation.getIsPaid()))
                .build();
        enqueue(RabbitMQConstants.EXCHANGE_NOTIFICATION, RabbitMQConstants.RK_NOTIFICATION_SHOWTIME_CANCELED,
                "SHOWTIME_CANCELED", reservation.getReservationCode(), event);
    }

    private void enqueue(String exchange, String routingKey, String eventType, String aggregateId, Object payload) {
        String json;
        try {
            json = objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Cannot serialize " + eventType + " for " + aggregateId, e);
        }
        outboxRepository.save(Outbox.builder()
                .aggregateType(AGGREGATE_BOOKING)
                .aggregateId(aggregateId)
                .eventType(eventType)
                .exchange(exchange)
                .routingKey(routingKey)
                .payload(json)
                .build());
        log.info("Enqueued outbox event {} for {}", eventType, aggregateId);
    }
}
