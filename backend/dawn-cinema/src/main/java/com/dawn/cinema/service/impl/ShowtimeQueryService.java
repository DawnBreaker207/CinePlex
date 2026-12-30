package com.dawn.cinema.service.impl;

import com.dawn.catalog.api.CatalogModuleApi;
import com.dawn.catalog.dto.response.MovieResponse;
import com.dawn.cinema.dto.request.ShowtimeFilterRequest;
import com.dawn.cinema.dto.response.ShowtimeResponse;
import com.dawn.cinema.helper.ShowtimeMappingHelper;
import com.dawn.cinema.model.Room;
import com.dawn.cinema.model.Showtime;
import com.dawn.cinema.model.Theater;
import com.dawn.cinema.policy.ShowtimeSchedulePolicy;
import com.dawn.cinema.repository.RoomRepository;
import com.dawn.cinema.repository.SeatInstanceRepository;
import com.dawn.cinema.repository.ShowtimeRepository;
import com.dawn.cinema.repository.TheaterRepository;
import com.dawn.common.core.constant.Constants;
import com.dawn.common.core.constant.ErrorCode;
import com.dawn.common.core.constant.SeatStatus;
import com.dawn.common.core.dto.response.ResponsePage;
import com.dawn.common.core.exception.wrapper.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Read-only query service for showtimes, separated from {@link ShowtimeServiceImpl} commands.
 */
@Service
@RequiredArgsConstructor
@Slf4j
@Transactional(readOnly = true)
public class ShowtimeQueryService {

    private final ShowtimeRepository showtimeRepository;
    private final CatalogModuleApi catalogModuleApi;
    private final TheaterRepository theaterRepository;
    private final RoomRepository roomRepository;
    private final SeatInstanceRepository seatInstanceRepository;
    private final Clock clock;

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

    Theater resolveTheater(Long roomId) {
        if (roomId == null) return null;
        return roomRepository.findById(roomId)
                .filter(room -> Boolean.TRUE.equals(room.getIsActive()))
                .map(room -> theaterRepository.findByIdAndIsActiveTrue(room.getTheaterId()).orElse(null))
                .orElse(null);
    }

    void enrichRoomNames(List<ShowtimeResponse> responses) {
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

    private boolean isBookableOnline(Showtime s) {
        return ShowtimeSchedulePolicy.isBookableOnline(s, LocalDateTime.now(clock));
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
}
