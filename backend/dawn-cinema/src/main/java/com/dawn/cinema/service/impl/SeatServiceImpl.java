package com.dawn.cinema.service.impl;

import com.dawn.cinema.dto.request.SeatRequest;
import com.dawn.cinema.dto.response.SeatResponse;
import com.dawn.cinema.model.Room;
import com.dawn.cinema.model.SeatInstance;
import com.dawn.cinema.model.SeatTemplate;
import com.dawn.cinema.model.Showtime;
import com.dawn.cinema.repository.RoomRepository;
import com.dawn.cinema.repository.SeatInstanceRepository;
import com.dawn.cinema.repository.SeatTemplateRepository;
import com.dawn.cinema.repository.ShowtimeRepository;
import com.dawn.cinema.service.SeatService;
import com.dawn.common.core.constant.ErrorCode;
import com.dawn.common.core.constant.SeatStatus;
import com.dawn.common.core.exception.wrapper.ResourceNotFoundException;
import com.dawn.common.core.exception.wrapper.SeatUnavailableException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class SeatServiceImpl implements SeatService {

    private final SeatInstanceRepository seatInstanceRepository;

    private final SeatTemplateRepository seatTemplateRepository;

    private final RoomRepository roomRepository;

    private final ShowtimeRepository showtimeRepository;

    @Override
    @Transactional
    public List<SeatResponse> getByShowtime(Long showtimeId) {
        log.info("Fetching seats for showtime id: {}", showtimeId);
        Showtime showtime = showtimeRepository
                .findById(showtimeId)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.SHOWTIME_NOT_FOUND.format()));

        List<SeatInstance> seats = seatInstanceRepository.findAllByShowtimeId(showtimeId);

        if (seats.isEmpty()) {
            log.warn("No seats found for showtime id: {}. Creating seats automatically.", showtimeId);
            showtime = showtimeRepository.findByIdForUpdate(showtimeId)
                    .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.SHOWTIME_NOT_FOUND.format()));
            seats = seatInstanceRepository.findAllByShowtimeId(showtimeId);
            if (seats.isEmpty()) {
                seats = create(showtime);
                log.info("Successfully created {} seats for showtime id: {}", seats.size(), showtimeId);
            }
        }

        Map<Long, SeatTemplate> templateMap = getSeatTemplateMap(showtime.getRoomId());
        return seats.stream()
                .map(s -> toResponse(s, templateMap.get(s.getSeatTemplateId())))
                .toList();
    }

    @Override
    @Transactional
    public List<SeatResponse> getAvailableSeatByShowtime(Long showtimeId) {
        log.info("Fetching available seats for showtime id: {}", showtimeId);

        Showtime showtime = showtimeRepository
                .findById(showtimeId)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.SHOWTIME_NOT_FOUND.format()));

        List<SeatInstance> allSeats = seatInstanceRepository.findAllByShowtimeId(showtimeId);
        if (allSeats.isEmpty()) {
            log.warn("No seats found for showtime id: {}. Creating seats before fetching available ones.", showtimeId);
            showtime = showtimeRepository.findByIdForUpdate(showtimeId)
                    .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.SHOWTIME_NOT_FOUND.format()));
            allSeats = seatInstanceRepository.findAllByShowtimeId(showtimeId);
            if (allSeats.isEmpty()) {
                create(showtime);
            }
        }

        Map<Long, SeatTemplate> templateMap = getSeatTemplateMap(showtime.getRoomId());
        return seatInstanceRepository
                .findByShowtimeIdAndStatus(showtimeId, SeatStatus.AVAILABLE.name())
                .stream()
                .map(s -> toResponse(s, templateMap.get(s.getSeatTemplateId())))
                .toList();
    }

    @Override
    public List<SeatResponse> findAllByReservationIds(List<Long> ids) {
        if (ids == null || ids.isEmpty()) return List.of();
        log.info("Batch fetching {} seats", ids.size());
        List<SeatInstance> seatInstances = seatInstanceRepository.findAllByReservationIdIn(ids);
        if (seatInstances.isEmpty()) return List.of();
        // Reservations may span rooms: build one template map per room,
        // otherwise seats outside the first instance's room map to null.
        Map<Long, List<SeatInstance>> byShowtime = seatInstances.stream()
                .collect(Collectors.groupingBy(SeatInstance::getShowtimeId));
        List<SeatResponse> out = new ArrayList<>();
        for (Map.Entry<Long, List<SeatInstance>> e : byShowtime.entrySet()) {
            Showtime showtime = showtimeRepository.findById(e.getKey()).orElse(null);
            Map<Long, SeatTemplate> templateMap = showtime != null
                    ? getSeatTemplateMap(showtime.getRoomId())
                    : Map.of();
            e.getValue().stream()
                    .map(s -> toResponse(s, templateMap.get(s.getSeatTemplateId())))
                    .forEach(out::add);
        }
        return out;
    }

    @Override
    @Transactional
    public List<SeatResponse> findByIdWithLock(List<Long> seatIds) {
        List<SeatInstance> seatInstances = seatInstanceRepository.findByIdWithLock(seatIds);
        if (seatInstances.isEmpty()) return List.of();
        Long showtimeId = seatInstances.getFirst().getShowtimeId();
        Showtime showtime = showtimeRepository.findById(showtimeId).orElse(null);
        Map<Long, SeatTemplate> templateMap = showtime != null
                ? getSeatTemplateMap(showtime.getRoomId())
                : Map.of();
        return seatInstances.stream()
                .map(s -> toResponse(s, templateMap.get(s.getSeatTemplateId())))
                .toList();
    }

    @Override
    public List<SeatResponse> findAllById(List<Long> seatIds) {
        List<SeatInstance> seatInstances = seatInstanceRepository.findAllById(seatIds);
        if (seatInstances.isEmpty()) return List.of();
        Long showtimeId = seatInstances.getFirst().getShowtimeId();
        Showtime showtime = showtimeRepository.findById(showtimeId).orElse(null);
        Map<Long, SeatTemplate> templateMap = showtime != null
                ? getSeatTemplateMap(showtime.getRoomId())
                : Map.of();
        return seatInstances.stream()
                .map(s -> toResponse(s, templateMap.get(s.getSeatTemplateId())))
                .toList();
    }

    @Override
    public List<SeatResponse> findAllByShowtimeId(Long showtimeId) {
        Showtime showtime = showtimeRepository.findById(showtimeId).orElse(null);
        Map<Long, SeatTemplate> templateMap = showtime != null
                ? getSeatTemplateMap(showtime.getRoomId())
                : Map.of();
        return seatInstanceRepository
                .findAllByShowtimeId(showtimeId)
                .stream()
                .map(s -> toResponse(s, templateMap.get(s.getSeatTemplateId())))
                .toList();
    }

    @Override
    public List<SeatResponse> findAllByReservationId(Long reservationId) {
        List<SeatInstance> seatInstances = seatInstanceRepository.findAllByReservationId(reservationId);
        if (seatInstances.isEmpty()) return List.of();
        Long showtimeId = seatInstances.getFirst().getShowtimeId();
        Showtime showtime = showtimeRepository.findById(showtimeId).orElse(null);
        Map<Long, SeatTemplate> templateMap = showtime != null
                ? getSeatTemplateMap(showtime.getRoomId())
                : Map.of();
        return seatInstances.stream()
                .map(s -> toResponse(s, templateMap.get(s.getSeatTemplateId())))
                .toList();
    }

    @Override
    public void saveAllSeat(List<SeatRequest> seatRequests) {
        if (seatRequests == null || seatRequests.isEmpty()) {
            return;
        }
        List<Long> seatIds = seatRequests.stream().map(SeatRequest::getId).toList();
        List<SeatInstance> existingSeats = seatInstanceRepository.findAllById(seatIds);
        Map<Long, SeatRequest> requestMap = seatRequests.stream().collect(Collectors.toMap(SeatRequest::getId, Function.identity()));

        for (SeatInstance seat : existingSeats) {
            SeatRequest request = requestMap.get(seat.getId());
            if (request.getStatus() != null) {
                seat.setStatus(request.getStatus().name());
            }
            seat.setReservationId(request.getReservationId());
        }

        seatInstanceRepository.saveAll(existingSeats);
    }

    @Override
    @Transactional
    public int bookSeats(Long showtimeId, List<Long> seatIds, Long reservationId) {
        if (seatIds == null || seatIds.isEmpty()) {
            throw new SeatUnavailableException(ErrorCode.SEAT_UNAVAILABLE.format());
        }
        int booked = seatInstanceRepository.bookSeats(showtimeId, seatIds, SeatStatus.BOOKED.name(), reservationId);
        if (booked != seatIds.size()) {
            // CAS matched only some rows; release the ones we just booked so no seat leaks
            int released = seatInstanceRepository.unbookSeats(reservationId, seatIds);
            log.warn("CAS book failed: expected {} seats, got {} for showtime {}; released {}",
                    seatIds.size(), booked, showtimeId, released);
            throw new SeatUnavailableException(ErrorCode.SEAT_UNAVAILABLE.format());
        }
        return booked;
    }

    @Override
    @Transactional
    public int unbookSeats(Long reservationId, List<Long> seatIds) {
        if (seatIds == null || seatIds.isEmpty()) {
            return 0;
        }
        return seatInstanceRepository.unbookSeats(reservationId, seatIds);
    }

    @Override
    @Transactional
    public List<SeatInstance> create(Showtime showtime) {
        if (showtime == null) {
            throw new IllegalArgumentException("Showtime cannot be null");
        }

        Long roomId = showtime.getRoomId();
        Room room = roomRepository.findById(roomId)
                .filter(r -> Boolean.TRUE.equals(r.getIsActive()))
                .orElseThrow(() -> new IllegalArgumentException("Room not found: " + roomId));

        List<SeatTemplate> templates = seatTemplateRepository.findByRoomIdAndIsActiveTrue(roomId);
        if (templates.isEmpty()) {
            throw new IllegalArgumentException("No seat templates found for room: " + roomId);
        }

        log.info("Creating {} seat instances for showtime id: {} in room id: {}", templates.size(), showtime.getId(), roomId);

        List<SeatInstance> seats = new ArrayList<>();
        for (SeatTemplate template : templates) {
            SeatInstance seat = SeatInstance.builder()
                    .showtimeId(showtime.getId())
                    .seatTemplateId(template.getId())
                    .status(SeatStatus.AVAILABLE.name())
                    .price("VIP".equals(template.getSeatType()) && showtime.getVipPrice() != null
                            ? showtime.getVipPrice()
                            : showtime.getPrice())
                    .build();
            seats.add(seat);
        }

        return seatInstanceRepository.saveAll(seats);
    }

    private Map<Long, SeatTemplate> getSeatTemplateMap(Long roomId) {
        return seatTemplateRepository.findByRoomId(roomId)
                .stream()
                .collect(Collectors.toMap(SeatTemplate::getId, Function.identity()));
    }

    private SeatResponse toResponse(SeatInstance seatInstance, SeatTemplate template) {
        if (template == null) {
            return SeatResponse.builder()
                    .id(seatInstance.getId())
                    .showtimeId(seatInstance.getShowtimeId())
                    .status(toSeatStatus(seatInstance.getStatus()))
                    .reservationId(seatInstance.getReservationId())
                    .price(seatInstance.getPrice())
                    .build();
        }
        return SeatResponse.builder()
                .id(seatInstance.getId())
                .showtimeId(seatInstance.getShowtimeId())
                .seatNumber(template.getRowLabel() + template.getSeatNumber())
                .seatType(template.getSeatType())
                .status(toSeatStatus(seatInstance.getStatus()))
                .reservationId(seatInstance.getReservationId())
                .price(seatInstance.getPrice())
                .build();
    }

    private SeatStatus toSeatStatus(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        try {
            return SeatStatus.valueOf(status);
        } catch (IllegalArgumentException e) {
            log.warn("Unknown seat status '{}', mapping to AVAILABLE", status);
            return SeatStatus.AVAILABLE;
        }
    }
}
