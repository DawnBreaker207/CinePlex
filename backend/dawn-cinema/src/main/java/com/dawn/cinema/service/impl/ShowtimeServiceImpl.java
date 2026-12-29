package com.dawn.cinema.service.impl;

import java.time.Clock;

import com.dawn.catalog.api.CatalogModuleApi;
import com.dawn.catalog.dto.response.MovieResponse;
import com.dawn.cinema.api.ShowtimeReservationGuard;
import com.dawn.cinema.dto.request.ShowtimeFilterRequest;
import com.dawn.cinema.dto.request.ShowtimeRequest;
import com.dawn.cinema.dto.response.ShowtimeResponse;
import com.dawn.cinema.helper.ShowtimeMappingHelper;
import com.dawn.cinema.model.*;
import com.dawn.cinema.repository.*;
import com.dawn.cinema.service.ShowtimeService;
import com.dawn.common.core.constant.Constants;
import com.dawn.common.core.constant.ErrorCode;
import com.dawn.common.core.constant.RabbitMQConstants;
import com.dawn.common.core.constant.SeatStatus;
import com.dawn.common.core.constant.ShowtimeStatus;
import com.dawn.common.core.dto.event.ShowtimeCanceledEvent;
import com.dawn.common.core.dto.response.ResponsePage;
import com.dawn.common.core.exception.wrapper.InvalidRequestException;
import com.dawn.common.core.exception.wrapper.ResourceNotFoundException;
import com.dawn.common.core.utils.AfterCommit;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.CachePut;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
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

    private final RabbitTemplate rabbitTemplate;
    private final Clock clock;

    private static final String STATUS_CANCELED = ShowtimeStatus.CANCELED.name();

    private boolean isBookableOnline(Showtime s) {
        if (s == null || STATUS_CANCELED.equals(s.getStatus()) || s.getShowDate() == null || s.getShowTime() == null) {
            return false;
        }
        LocalDateTime cutoff = LocalDateTime.now(clock).plusMinutes(Constants.ONLINE_BOOKING_CUTOFF_MINUTES);
        return LocalDateTime.of(s.getShowDate(), s.getShowTime()).isAfter(cutoff);
    }

    private void enrichSeatCounts(List<ShowtimeResponse> responses) {
        if (responses.isEmpty()) return;
        List<Long> ids = responses.stream().map(ShowtimeResponse::getId).distinct().toList();
        Map<Long, Long> totalByShowtime = seatInstanceRepository.countTotalByShowtimeIds(ids)
                .stream().collect(Collectors.toMap(
                        SeatInstanceRepository.SeatCount::getShowtimeId,
                        SeatInstanceRepository.SeatCount::getTotal));
        Map<Long, Long> availableByShowtime = seatInstanceRepository.countAvailableByShowtimeIds(ids)
                .stream().collect(Collectors.toMap(
                        SeatInstanceRepository.SeatCount::getShowtimeId,
                        SeatInstanceRepository.SeatCount::getTotal));
        responses.forEach(r -> {
            r.setTotalSeats(totalByShowtime.getOrDefault(r.getId(), 0L).intValue());
            r.setAvailableSeats(availableByShowtime.getOrDefault(r.getId(), 0L).intValue());
        });
    }

    @Override
    public List<ShowtimeResponse> getByDate(LocalDate date) {
        log.info("Fetching showtime for date: {}", date);
        List<Showtime> showtimes = showtimeRepository
                .findActiveByShowDate(date)
                .stream()
                .filter(this::isBookableOnline)
                .toList();
        List<ShowtimeResponse> responses = mapShowtimes(showtimes);
        enrichSeatCounts(responses);
        enrichRoomNames(responses);
        return responses;
    }

    @Override
    public ResponsePage<ShowtimeResponse> getByMovie(Long movieId, Pageable pageable) {
        return getByMovie(movieId, false, pageable);
    }

    @Override
    public ResponsePage<ShowtimeResponse> getByMovie(Long movieId, boolean includePast, Pageable pageable) {
        log.info("Fetching showtime for movie id: {} (includePast={})", movieId, includePast);
        LocalDateTime cutoff = LocalDateTime.now(clock).plusMinutes(Constants.ONLINE_BOOKING_CUTOFF_MINUTES);
        Page<Showtime> showtimes = includePast
                ? showtimeRepository.findByMovieIdInActiveRooms(movieId, pageable)
                : showtimeRepository.findActiveUpcomingByMovieId(
                        movieId, cutoff.toLocalDate(), cutoff.toLocalTime(), pageable);
        MovieResponse movie = catalogModuleApi.findMovieById(movieId);
        Map<Long, Theater> theaters = theatersByShowtimes(showtimes.getContent(), true);
        Page<ShowtimeResponse> page = showtimes.map(showtime -> ShowtimeMappingHelper.map(
                showtime, movie, theaters.get(showtime.getRoomId())));
        enrichSeatCounts(page.getContent());
        enrichRoomNames(page.getContent());
        return ResponsePage.of(page);
    }

    @Override
    public ResponsePage<ShowtimeResponse> getByTheater(ShowtimeFilterRequest req, Pageable pageable) {
        LocalDate start = req.getStartDate() != null ? req.getStartDate() : LocalDate.now(clock);
        LocalDate end = req.getEndDate() != null ? req.getEndDate() : start.plusDays(30);
        boolean includePast = Boolean.TRUE.equals(req.getIncludePast());
        LocalDateTime cutoff = LocalDateTime.now(clock).plusMinutes(Constants.ONLINE_BOOKING_CUTOFF_MINUTES);
        log.info("Fetching showtime for theater id: {} (includePast={})", req.getTheaterId(), includePast);
        Theater theater = theaterRepository
                .findByIdAndIsActiveTrue(req.getTheaterId())
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.THEATER_NOT_FOUND.format()));
        Page<Showtime> showtimePage = showtimeRepository
                .findByTheater(theater.getId(), start, end, includePast, cutoff.toLocalDate(), cutoff.toLocalTime(), pageable);
        List<Long> movieIds = showtimePage.getContent()
                .stream()
                .map(Showtime::getMovieId)
                .distinct()
                .toList();
        Map<Long, MovieResponse> movieCache = catalogModuleApi
                .findMoviesByIds(movieIds)
                .stream()
                .collect(Collectors.toMap(MovieResponse::getId, Function.identity()));
        Page<ShowtimeResponse> page = showtimePage.map(
                showtime -> ShowtimeMappingHelper.map(
                        showtime,
                        movieCache.get(showtime.getMovieId()),
                        theater));
        enrichSeatCounts(page.getContent());
        enrichRoomNames(page.getContent());
        return ResponsePage.of(page);
    }

    @Override
    public List<ShowtimeResponse> getAvailableShowtime(LocalDate date) {
        log.info("Fetching available showtime from date: {}", date);
        List<Showtime> showtimes = showtimeRepository
                .findAvailableShowtimeFromDate(date)
                .stream()
                .filter(this::isBookableOnline)
                .toList();
        List<ShowtimeResponse> responses = mapShowtimes(showtimes);
        enrichSeatCounts(responses);
        enrichRoomNames(responses);
        return responses;
    }

    @Override
    public List<ShowtimeResponse> findAllByIds(List<Long> ids) {
        if (ids == null || ids.isEmpty()) return List.of();

        log.info("Batch fetching {} showtimes", ids.size());

        List<Showtime> showtimes = showtimeRepository.findByIdIn(ids);

        List<Long> movieIds = showtimes.stream()
                .map(Showtime::getMovieId)
                .distinct()
                .toList();

        Map<Long, MovieResponse> movieMap = movieIds.isEmpty()
                ? Map.of()
                : catalogModuleApi.findMoviesByIds(movieIds)
                .stream()
                .collect(Collectors.toMap(MovieResponse::getId, m -> m));
        Map<Long, Theater> theaters = theatersByShowtimes(showtimes, false);
        List<ShowtimeResponse> responses = showtimes.stream()
                .map(showtime -> ShowtimeMappingHelper.map(showtime, movieMap.get(showtime.getMovieId()),
                        theaters.get(showtime.getRoomId())))
                .toList();
        enrichSeatCounts(responses);
        enrichRoomNames(responses);
        return responses;
    }

    @Override
    public List<ShowtimeResponse> getAvailableShowtimeForMovie(Long movieId, LocalDate date) {
        log.info("Fetching available showtime for movie id: {} from date {}", movieId, date);
        List<Showtime> showtimes = showtimeRepository
                .findAvailableByMovieIdFromDate(movieId, date)
                .stream()
                .filter(this::isBookableOnline)
                .toList();
        List<ShowtimeResponse> responses = mapShowtimes(showtimes);
        enrichSeatCounts(responses);
        enrichRoomNames(responses);
        return responses;
    }

    @Override
    public ShowtimeResponse getById(Long id) {
        log.info("Fetching showtime with id {}", id);
        return showtimeRepository
                .findById(id)
                .map(showtime -> {
                    MovieResponse movie = catalogModuleApi.findMovieById(showtime.getMovieId());
                    Theater theater = resolveTheater(showtime.getRoomId());
                    ShowtimeResponse response = ShowtimeMappingHelper.map(showtime, movie, theater);
                    enrichRoomNames(List.of(response));
                    response.setAvailableSeats(
                            (int) seatInstanceRepository.findByShowtimeIdAndStatus(id, SeatStatus.AVAILABLE.name()).size());
                    return response;
                })
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.SHOWTIME_NOT_FOUND.format()));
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
        Theater theater = resolveTheater(updatedShowtime.getRoomId());
        ShowtimeResponse response = ShowtimeMappingHelper.map(updatedShowtime, movie, theater);
        enrichRoomNames(List.of(response));
        return response;
    }

    @Override
    @Transactional
    @CacheEvict(value = SHOWTIME_CACHE, key = "'id:' + #id")
    public ShowtimeResponse cancelShowtime(Long id) {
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
        Theater theater = resolveTheater(showtime.getRoomId());
        MovieResponse movie = catalogModuleApi.findMovieById(showtime.getMovieId());
        ShowtimeResponse response = ShowtimeMappingHelper.map(showtime, movie, theater);
        enrichRoomNames(List.of(response));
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

    private static final int FALLBACK_DURATION_MINUTES = 120;

    private void checkNoOverlap(Long roomId, LocalDate date, LocalTime start,
            Integer durationMinutes, Long excludeId) {
        if (roomId == null || date == null || start == null) {
            return;
        }
        LocalDateTime newStart = LocalDateTime.of(date, start);
        LocalDateTime newEnd = newStart.plusMinutes(
                (durationMinutes != null ? durationMinutes : FALLBACK_DURATION_MINUTES) + CLEANING_BUFFER_MINUTES);
        List<Showtime> existing = new ArrayList<>(showtimeRepository.findByRoomIdAndShowDate(roomId, date.minusDays(1)));
        existing.addAll(showtimeRepository.findByRoomIdAndShowDate(roomId, date));
        Map<Long, Integer> durations = catalogModuleApi
                .findMoviesByIds(existing.stream()
                        .map(Showtime::getMovieId).filter(Objects::nonNull).distinct().toList())
                .stream()
                .collect(Collectors.toMap(MovieResponse::getId, MovieResponse::getDuration, (a, b) -> a));
        for (Showtime s : existing) {
            if ((excludeId != null && excludeId.equals(s.getId()))
                    || s.getShowTime() == null
                    || STATUS_CANCELED.equals(s.getStatus())) {
                continue;
            }
            LocalDateTime sStart = LocalDateTime.of(s.getShowDate(), s.getShowTime());
            Integer d = durations.get(s.getMovieId());
            LocalDateTime sEnd = sStart.plusMinutes(
                    (d != null ? d : FALLBACK_DURATION_MINUTES) + CLEANING_BUFFER_MINUTES);
            if (newStart.isBefore(sEnd) && sStart.isBefore(newEnd)) {
                throw new InvalidRequestException(ErrorCode.SHOWTIME_OVERLAP);
            }
        }
    }

    private void createSeatInstances(Showtime showtime) {
        List<SeatTemplate> templates = seatTemplateRepository.findByRoomIdAndIsActiveTrue(showtime.getRoomId());
        List<SeatInstance> seats = new ArrayList<>();

        for (SeatTemplate template : templates) {
            SeatInstance seat = SeatInstance
                    .builder()
                    .showtimeId(showtime.getId())
                    .seatTemplateId(template.getId())
                    .status(SeatStatus.AVAILABLE.name())
                    .price("VIP".equals(template.getSeatType()) && showtime.getVipPrice() != null
                            ? showtime.getVipPrice()
                            : showtime.getPrice())
                    .build();
            seats.add(seat);
        }

        seatInstanceRepository.saveAll(seats);
    }

    private Theater resolveTheater(Long roomId) {
        if (roomId == null) return null;
        return roomRepository.findById(roomId)
                .filter(room -> Boolean.TRUE.equals(room.getIsActive()))
                .map(room -> theaterRepository.findByIdAndIsActiveTrue(room.getTheaterId()).orElse(null))
                .orElse(null);
    }

    private List<ShowtimeResponse> mapShowtimes(List<Showtime> showtimes) {
        if (showtimes.isEmpty()) {
            return List.of();
        }
        List<Long> movieIds = showtimes.stream().map(Showtime::getMovieId).distinct().toList();
        Map<Long, MovieResponse> movies = catalogModuleApi.findMoviesByIds(movieIds).stream()
                .collect(Collectors.toMap(MovieResponse::getId, Function.identity()));
        Map<Long, Theater> theaters = theatersByShowtimes(showtimes, true);
        List<ShowtimeResponse> responses = showtimes.stream()
                .map(showtime -> ShowtimeMappingHelper.map(
                        showtime, movies.get(showtime.getMovieId()), theaters.get(showtime.getRoomId())))
                .toList();
        enrichRoomNames(responses);
        return responses;
    }

    private void enrichRoomNames(List<ShowtimeResponse> responses) {
        if (responses.isEmpty()) {
            return;
        }
        List<Long> roomIds = responses.stream()
                .map(ShowtimeResponse::getRoomId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (roomIds.isEmpty()) {
            return;
        }
        Map<Long, String> names = roomRepository.findAllById(roomIds).stream()
                .filter(room -> room.getName() != null)
                .collect(Collectors.toMap(Room::getId, Room::getName, (a, b) -> a));
        responses.forEach(r -> {
            if (r.getRoomName() == null && r.getRoomId() != null) {
                r.setRoomName(names.get(r.getRoomId()));
            }
        });
    }

    private Map<Long, Theater> theatersByShowtimes(List<Showtime> showtimes, boolean activeOnly) {
        List<Long> roomIds = showtimes.stream().map(Showtime::getRoomId).distinct().toList();
        if (roomIds.isEmpty()) {
            return Map.of();
        }
        List<Room> rooms = roomRepository.findAllById(roomIds).stream()
                .filter(room -> !activeOnly || Boolean.TRUE.equals(room.getIsActive()))
                .toList();
        List<Long> theaterIds = rooms.stream().map(Room::getTheaterId).distinct().toList();
        Map<Long, Theater> theaters = theaterIds.isEmpty()
                ? Map.of()
                : theaterRepository.findAllById(theaterIds).stream()
                        .filter(theater -> !activeOnly || Boolean.TRUE.equals(theater.getIsActive()))
                        .collect(Collectors.toMap(Theater::getId, Function.identity()));
        return rooms.stream()
                .filter(room -> theaters.containsKey(room.getTheaterId()))
                .collect(Collectors.toMap(Room::getId, room -> theaters.get(room.getTheaterId())));
    }

    private LocalTime calculateEndTime(LocalTime start, Integer durationMinutes) {
        return start.plusMinutes((durationMinutes != null ? durationMinutes : FALLBACK_DURATION_MINUTES)
                + CLEANING_BUFFER_MINUTES);
    }

    private java.math.BigDecimal vipPrice(java.math.BigDecimal price, java.math.BigDecimal requestedVipPrice) {
        return requestedVipPrice != null ? requestedVipPrice : price.add(new java.math.BigDecimal("10000"));
    }
}
