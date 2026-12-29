package com.dawn.cinema.service.impl;

import com.dawn.catalog.api.CatalogModuleApi;
import com.dawn.catalog.dto.response.MovieResponse;
import com.dawn.cinema.api.ShowtimeReservationGuard;
import com.dawn.cinema.dto.request.ShowtimeFilterRequest;
import com.dawn.cinema.dto.request.ShowtimeRequest;
import com.dawn.cinema.dto.response.ShowtimeResponse;
import com.dawn.cinema.helper.ShowtimeMappingHelper;
import com.dawn.cinema.policy.ShowtimeSchedulePolicy;
import com.dawn.cinema.model.*;
import com.dawn.cinema.repository.*;
import com.dawn.cinema.service.PricingService;
import com.dawn.cinema.service.ShowtimeService;
import com.dawn.common.core.annotation.AuditLog;
import com.dawn.common.core.constant.ErrorCode;
import com.dawn.common.core.constant.RabbitMQConstants;
import com.dawn.common.core.constant.ShowtimeStatus;
import com.dawn.common.core.dto.event.ShowtimeCanceledEvent;
import com.dawn.common.core.dto.response.ResponsePage;
import com.dawn.common.core.exception.ApiException;
import com.dawn.common.core.exception.wrapper.InvalidRequestException;
import com.dawn.common.core.exception.wrapper.ResourceNotFoundException;
import com.dawn.common.core.utils.AfterCommit;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.CachePut;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class ShowtimeServiceImpl implements ShowtimeService {
    public static final String SHOWTIME_CACHE = "showtime";
    private static final int CLEANING_BUFFER_MINUTES = 15;

    private final ShowtimeRepository showtimeRepository;

    private final CatalogModuleApi catalogModuleApi;

    private final TheaterRepository theaterRepository;

    private final RoomRepository roomRepository;

    private final SeatTemplateRepository seatTemplateRepository;

    private final SeatInstanceRepository seatInstanceRepository;
    private final ShowtimeReservationGuard reservationGuard;
    private final PricingService pricingService;

    private final RabbitTemplate rabbitTemplate;
    private final ShowtimeQueryService showtimeQueryService;

    private static final String STATUS_CANCELED = ShowtimeStatus.CANCELED.name();

    @Override
    @Transactional(readOnly = true)
    public List<ShowtimeResponse> getByDate(LocalDate date) {
        return showtimeQueryService.getByDate(date);
    }

    @Override
    @Transactional(readOnly = true)
    public ResponsePage<ShowtimeResponse> getByMovie(Long movieId, Pageable pageable) {
        return getByMovie(movieId, false, pageable);
    }

    @Override
    @Transactional(readOnly = true)
    public ResponsePage<ShowtimeResponse> getByMovie(Long movieId, boolean includePast, Pageable pageable) {
        return showtimeQueryService.getByMovie(movieId, includePast, pageable);
    }

    @Override
    @Transactional(readOnly = true)
    public ResponsePage<ShowtimeResponse> getByTheater(ShowtimeFilterRequest req, Pageable pageable) {
        return showtimeQueryService.getByTheater(req, pageable);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ShowtimeResponse> getAvailableShowtime(LocalDate date) {
        return showtimeQueryService.getAvailableShowtime(date);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ShowtimeResponse> findAllByIds(List<Long> ids) {
        return showtimeQueryService.findAllByIds(ids);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ShowtimeResponse> getAvailableShowtimeForMovie(Long movieId, LocalDate date) {
        return showtimeQueryService.getAvailableShowtimeForMovie(movieId, date);
    }

    @Override
    @Transactional(readOnly = true)
    public ShowtimeResponse getById(Long id) {
        return showtimeQueryService.getById(id);
    }

    @Override
    @Transactional
    public ShowtimeResponse add(ShowtimeRequest showtimeRequest) {
        log.info("Adding new showtime for movie id: {} at theater id: {}", showtimeRequest.getMovieId(), showtimeRequest.getTheaterId());

        MovieResponse movie = catalogModuleApi.findMovieById(showtimeRequest.getMovieId());

        Theater theater = theaterRepository
                .findByIdAndIsActiveTrue(showtimeRequest.getTheaterId())
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.THEATER_NOT_FOUND.format()));

        List<Room> rooms = roomRepository.findByTheaterIdAndIsActiveTrue(theater.getId());
        if (rooms.isEmpty()) {
            throw new IllegalArgumentException("No rooms found for theater: " + theater.getId());
        }
        Room room = rooms.getFirst();

        checkNoOverlap(room.getId(), showtimeRequest.getShowDate(), showtimeRequest.getShowTime(),
                movie.getDuration(), null);

        Showtime showtime = Showtime
                .builder()
                .movieId(movie.getId())
                .roomId(room.getId())
                .showDate(showtimeRequest.getShowDate())
                .showTime(showtimeRequest.getShowTime())
                .endTime(calculateEndTime(showtimeRequest.getShowTime(), movie.getDuration()))
                .price(showtimeRequest.getPrice())
                .vipPrice(vipPrice(showtimeRequest.getPrice(), showtimeRequest.getVipPrice()))
                .build();

        Showtime savedShowtime = showtimeRepository.save(showtime);
        log.info("Saved showtime with ID: {}", savedShowtime.getId());

        createSeatInstances(savedShowtime);

        log.info("Created seat instances for showtime ID: {}", savedShowtime.getId());
        return ShowtimeMappingHelper.map(savedShowtime, movie, theater, room);
    }

    @Override
    @Transactional
    @CachePut(value = SHOWTIME_CACHE, key = "'id:' + #id")
    public ShowtimeResponse update(Long id, ShowtimeRequest showtimeDetails) {
        log.info("Updating showtime with id: {}", id);
        Showtime showtime = showtimeRepository
                .findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.SHOWTIME_NOT_FOUND.format()));

        MovieResponse movie = showtimeDetails.getMovieId() != null
                ? catalogModuleApi.findMovieById(showtimeDetails.getMovieId())
                : catalogModuleApi.findMovieById(showtime.getMovieId());
        if (showtimeDetails.getMovieId() != null) {
            showtime.setMovieId(movie.getId());
        }

        if (showtimeDetails.getTheaterId() != null) {
            theaterRepository.findByIdAndIsActiveTrue(showtimeDetails.getTheaterId())
                    .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.THEATER_NOT_FOUND.format()));
            List<Room> rooms = roomRepository.findByTheaterIdAndIsActiveTrue(showtimeDetails.getTheaterId());
            if (rooms.isEmpty()) {
                throw new IllegalArgumentException("No active rooms found for theater: " + showtimeDetails.getTheaterId());
            }
            showtime.setRoomId(rooms.getFirst().getId());
        } else {
            Room room = roomRepository.findById(showtime.getRoomId())
                    .filter(existingRoom -> Boolean.TRUE.equals(existingRoom.getIsActive()))
                    .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.ROOM_NOT_FOUND.format()));
            theaterRepository.findByIdAndIsActiveTrue(room.getTheaterId())
                    .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.THEATER_NOT_FOUND.format()));
        }

        if (showtimeDetails.getShowDate() != null) {
            showtime.setShowDate(showtimeDetails.getShowDate());
        }

        if (showtimeDetails.getShowTime() != null) {
            showtime.setShowTime(showtimeDetails.getShowTime());
        }

        if (showtimeDetails.getPrice() != null) {
            showtime.setPrice(showtimeDetails.getPrice());
        }
        if (showtimeDetails.getVipPrice() != null) {
            showtime.setVipPrice(showtimeDetails.getVipPrice());
        } else if (showtime.getVipPrice() == null) {
            showtime.setVipPrice(vipPrice(showtime.getPrice(), null));
        }

        showtime.setEndTime(calculateEndTime(showtime.getShowTime(), movie.getDuration()));
        checkNoOverlap(showtime.getRoomId(), showtime.getShowDate(), showtime.getShowTime(),
                movie.getDuration(), id);

        Showtime updatedShowtime = showtimeRepository.save(showtime);
        seatInstanceRepository.updatePricesForShowtime(updatedShowtime.getId(), updatedShowtime.getPrice(),
                updatedShowtime.getVipPrice());
        log.info("Updated showtime with ID: {}", updatedShowtime.getId());
        Theater theater = showtimeQueryService.resolveTheater(updatedShowtime.getRoomId());
        ShowtimeResponse response = ShowtimeMappingHelper.map(updatedShowtime, movie, theater);
        showtimeQueryService.enrichRoomNames(List.of(response));
        return response;
    }

    @Override
    @Transactional
    @CacheEvict(value = SHOWTIME_CACHE, key = "'id:' + #id")
    @AuditLog(action = "'SHOWTIME_CANCELED'", entity = "'SHOWTIME'", entityId = "#id",
            fromState = "'ACTIVE'", toState = "'CANCELED'",
            metadata = "'FORCE_MAJEURE reason=' + #reason")
    public ShowtimeResponse cancelShowtime(Long id, String reason) {
        if (reason == null || reason.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Lý do bất khả kháng là bắt buộc");
        }
        Showtime showtime = showtimeRepository
                .findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.SHOWTIME_NOT_FOUND.format()));
        if (!STATUS_CANCELED.equals(showtime.getStatus())) {
            showtime.setStatus(STATUS_CANCELED);
            showtimeRepository.save(showtime);
            AfterCommit.run("showtime-canceled-" + id, () -> {
                try {
                    rabbitTemplate.convertAndSend(
                            RabbitMQConstants.EXCHANGE_CINEMA,
                            RabbitMQConstants.RK_CINEMA_SHOWTIME_CANCELED,
                            ShowtimeCanceledEvent.builder().showtimeId(id).build());
                } catch (RuntimeException e) {
                    log.warn("Showtime canceled event not queued for {}", id, e);
                }
            });
        }
        Theater theater = showtimeQueryService.resolveTheater(showtime.getRoomId());
        MovieResponse movie = catalogModuleApi.findMovieById(showtime.getMovieId());
        ShowtimeResponse response = ShowtimeMappingHelper.map(showtime, movie, theater);
        showtimeQueryService.enrichRoomNames(List.of(response));
        return response;
    }

    @Override
    @Transactional
    @CacheEvict(value = SHOWTIME_CACHE, key = "'id:' + #id")
    public void delete(Long id) {
        log.info("Deleting showtime with id: {}", id);
        Showtime showtime = showtimeRepository
                .findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.SHOWTIME_NOT_FOUND.format()));
        if (reservationGuard.hasPendingOrConfirmedReservations(id)) {
            throw new InvalidRequestException(ErrorCode.SHOWTIME_HAS_RESERVATIONS);
        }

        List<SeatInstance> seats = seatInstanceRepository.findAllByShowtimeId(id);

        if (seats != null && !seats.isEmpty()) {
            log.info("Deleting {} seats for showtime ID: {}", seats.size(), id);
            seatInstanceRepository.deleteAll(seats);
        }

        showtimeRepository.delete(showtime);
        log.info("Deleted showtime with ID: {}", id);
    }

    private void checkNoOverlap(Long roomId, LocalDate date, LocalTime start,
            Integer durationMinutes, Long excludeId) {
        if (roomId == null || date == null || start == null) {
            return;
        }
        List<Showtime> existing = new ArrayList<>(showtimeRepository.findByRoomIdAndShowDate(roomId, date.minusDays(1)));
        existing.addAll(showtimeRepository.findByRoomIdAndShowDate(roomId, date));
        Map<Long, Integer> durations = catalogModuleApi
                .findMoviesByIds(existing.stream()
                        .map(Showtime::getMovieId).filter(Objects::nonNull).distinct().toList())
                .stream()
                .collect(Collectors.toMap(MovieResponse::getId, MovieResponse::getDuration, (a, b) -> a));
        if (ShowtimeSchedulePolicy.hasOverlap(date, start, durationMinutes, excludeId, existing, durations)) {
            throw new InvalidRequestException(ErrorCode.SHOWTIME_OVERLAP);
        }
    }

    private void createSeatInstances(Showtime showtime) {
        List<SeatTemplate> templates = seatTemplateRepository.findByRoomIdAndIsActiveTrue(showtime.getRoomId());
        List<SeatInstance> instances = ShowtimeSchedulePolicy.buildSeatInstances(showtime, templates);
        try {
            Map<String, BigDecimal> dynamicPrices = pricingService.quotePricesForDateTime(
                    showtime.getShowDate(), showtime.getShowTime());
            Map<Long, String> seatTypeByTemplate = templates.stream()
                    .collect(Collectors.toMap(SeatTemplate::getId, SeatTemplate::getSeatType, (a, b) -> a));
            for (SeatInstance si : instances) {
                String type = seatTypeByTemplate.getOrDefault(si.getSeatTemplateId(), "NORMAL");
                BigDecimal price = dynamicPrices.get(type);
                if (price != null) {
                    si.setPrice(price);
                }
            }
        } catch (RuntimeException ex) {
            log.warn("Dynamic pricing unavailable for new showtime {}, using fallback showtime prices: {}",
                    showtime.getId(), ex.getMessage());
        }
        seatInstanceRepository.saveAll(instances);
    }

    private LocalTime calculateEndTime(LocalTime start, Integer durationMinutes) {
        return ShowtimeSchedulePolicy.calculateEndTime(start, durationMinutes);
    }

    private java.math.BigDecimal vipPrice(java.math.BigDecimal price, java.math.BigDecimal requestedVipPrice) {
        return ShowtimeSchedulePolicy.resolveVipPrice(price, requestedVipPrice);
    }
}
