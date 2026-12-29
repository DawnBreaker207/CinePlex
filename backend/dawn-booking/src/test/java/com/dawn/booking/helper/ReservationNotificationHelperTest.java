package com.dawn.booking.helper;

import com.dawn.booking.dto.response.SseDTO;
import com.dawn.booking.service.ReservationRedisService;
import com.dawn.catalog.api.CatalogModuleApi;
import com.dawn.cinema.api.CinemaModuleApi;
import com.dawn.cinema.dto.response.SeatResponse;
import com.dawn.common.core.constant.Constants;
import com.dawn.common.core.outbox.OutboxRepository;
import com.dawn.identity.api.IdentityModuleApi;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.PlatformTransactionManager;

import java.time.Clock;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReservationNotificationHelperTest {

    private static final Long SHOWTIME_ID = 10L;
    private static final Long ACTOR_USER_ID = 20L;

    @Mock
    private OutboxRepository outboxRepository;
    @Mock
    private ObjectMapper objectMapper;
    @Mock
    private CatalogModuleApi catalogApi;
    @Mock
    private CinemaModuleApi cinemaApi;
    @Mock
    private IdentityModuleApi identityApi;
    @Mock
    private ReservationRedisService reservationRedisService;
    @Mock
    private PlatformTransactionManager transactionManager;

    private ReservationNotificationHelper helper;

    @BeforeEach
    void setUp() {
        helper = new ReservationNotificationHelper(
                outboxRepository, objectMapper, catalogApi, cinemaApi, identityApi,
                reservationRedisService, Clock.systemUTC(), transactionManager);
        when(cinemaApi.findSeatsByShowtime(SHOWTIME_ID))
                .thenReturn(List.of(SeatResponse.builder().id(101L).build()));
        when(reservationRedisService.getLockedSeatsByShowtime(SHOWTIME_ID, List.of(101L)))
                .thenReturn(List.of(SseDTO.builder().seatId(101L).reservationId("CP-1").build()));
    }

    @Test
    void publishesChangedSeatIdsSeparatelyFromTheReservationSnapshot() {
        helper.seatsChangedAfterCommit(
                SHOWTIME_ID, ACTOR_USER_ID, List.of(102L), Constants.SSE_SEAT_BOOKED);

        ArgumentCaptor<Map<String, Object>> payloadCaptor = ArgumentCaptor.forClass(Map.class);
        verify(reservationRedisService).publishSeatEvent(eq(SHOWTIME_ID), payloadCaptor.capture());
        Map<String, Object> payload = payloadCaptor.getValue();

        assertThat(payload).containsEntry(Constants.SSE_FIELD_EVENT, Constants.SSE_SEAT_BOOKED)
                .containsEntry(Constants.SSE_FIELD_SHOWTIME_ID, SHOWTIME_ID)
                .containsEntry(Constants.SSE_FIELD_SEAT_IDS, List.of(102L))
                .containsEntry(Constants.SSE_FIELD_ACTOR_USER_ID, ACTOR_USER_ID)
                .containsEntry(Constants.SSE_FIELD_SEAT_RESERVATIONS,
                        List.of(SseDTO.builder().seatId(101L).reservationId("CP-1").build()));
    }
}
