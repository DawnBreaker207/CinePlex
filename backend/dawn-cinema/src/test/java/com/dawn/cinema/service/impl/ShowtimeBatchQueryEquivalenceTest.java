package com.dawn.cinema.service.impl;

import com.dawn.catalog.api.CatalogModuleApi;
import com.dawn.catalog.dto.response.MovieResponse;
import com.dawn.cinema.api.ShowtimeReservationGuard;
import com.dawn.cinema.helper.ShowtimeSeatHelper;
import com.dawn.cinema.helper.ShowtimeVenueHelper;
import com.dawn.cinema.service.PricingService;
import com.dawn.cinema.model.Room;
import com.dawn.cinema.model.Showtime;
import com.dawn.cinema.model.Theater;
import com.dawn.cinema.repository.*;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

import java.math.BigDecimal;
import java.time.*;
import java.util.List;
import java.util.stream.LongStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.*;

/**
 * Query-count regression guard:
 * verifies ShowtimeServiceImpl.getByDate enriches 25 showtimes using constant O(1) batch calls
 * instead of per-showtime N+1 lookups.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("Showtime batch query-count N+1 regression guard")
class ShowtimeBatchQueryEquivalenceTest {

    @Mock ShowtimeRepository showtimeRepository;
    @Mock CatalogModuleApi catalogModuleApi;
    @Mock TheaterRepository theaterRepository;
    @Mock RoomRepository roomRepository;
    @Mock SeatTemplateRepository seatTemplateRepository;
    @Mock SeatInstanceRepository seatInstanceRepository;
    @Mock ShowtimeReservationGuard reservationGuard;
    @Mock PricingService pricingService;
    @Mock RabbitTemplate rabbitTemplate;

    @Test
    void enriches25ShowtimesWithConstantBatchRepositoryCalls() {
        Clock clock = Clock.fixed(Instant.parse("2026-12-29T01:00:00Z"), ZoneOffset.UTC);
        ShowtimeQueryService queryService = new ShowtimeQueryService(
                showtimeRepository, catalogModuleApi, theaterRepository, roomRepository, seatInstanceRepository, clock);
        ShowtimeServiceImpl service = new ShowtimeServiceImpl(
                showtimeRepository, catalogModuleApi,
                new ShowtimeVenueHelper(theaterRepository, roomRepository),
                new ShowtimeSeatHelper(seatTemplateRepository, seatInstanceRepository, pricingService),
                reservationGuard, rabbitTemplate, queryService);

        LocalDate target = LocalDate.of(2026, 12, 30);
        List<Showtime> showtimes = LongStream.rangeClosed(1, 25)
                .mapToObj(i -> (Showtime) Showtime.builder()
                        .id(i).movieId(i % 5 + 1).roomId(i % 3 + 1)
                        .showDate(target).showTime(LocalTime.of(10, 0))
                        .price(new BigDecimal("75000")).status("ACTIVE")
                        .build())
                .toList();

        when(showtimeRepository.findActiveByShowDate(target)).thenReturn(showtimes);
        when(catalogModuleApi.findMoviesByIds(anyList())).thenReturn(
                LongStream.rangeClosed(1, 5)
                        .mapToObj(m -> (MovieResponse) MovieResponse.builder().id(m).title("M" + m).duration(120).build())
                        .toList());
        when(roomRepository.findAllById(anyList())).thenReturn(
                LongStream.rangeClosed(1, 3)
                        .mapToObj(r -> (Room) Room.builder().id(r).theaterId(1L).name("R" + r).isActive(true).build())
                        .toList());
        when(theaterRepository.findAllById(anyList())).thenReturn(
                List.of(Theater.builder().id(1L).name("T1").isActive(true).build()));
        when(seatInstanceRepository.countTotalByShowtimeIds(anyList())).thenReturn(List.of());
        when(seatInstanceRepository.countAvailableByShowtimeIds(anyList())).thenReturn(List.of());

        var result = service.getByDate(target);
        assertThat(result).hasSize(25);

        // Strict O(1) batch calls — NEVER 25x N+1!
        verify(catalogModuleApi, times(1)).findMoviesByIds(anyList());
        verify(seatInstanceRepository, times(1)).countTotalByShowtimeIds(anyList());
        verify(seatInstanceRepository, times(1)).countAvailableByShowtimeIds(anyList());
        verify(theaterRepository, times(1)).findAllById(anyList());
    }
}
