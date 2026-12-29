package com.dawn.cinema.service.impl;

import com.dawn.cinema.dto.request.TheaterRequest;
import com.dawn.cinema.dto.response.TheaterResponse;
import com.dawn.cinema.helper.TheaterMappingHelper;
import com.dawn.cinema.model.Theater;
import com.dawn.cinema.repository.RoomRepository;
import com.dawn.cinema.repository.ShowtimeRepository;
import com.dawn.cinema.repository.TheaterRepository;
import com.dawn.cinema.service.TheaterService;
import com.dawn.common.core.constant.ErrorCode;
import com.dawn.common.core.dto.response.ResponsePage;
import com.dawn.common.core.exception.wrapper.ResourceNotFoundException;
import com.dawn.common.core.service.AuditLogService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class TheaterServiceImpl implements TheaterService {
    public static final String THEATER_CACHE = "theater";

    private final TheaterRepository theaterRepository;
    private final ShowtimeRepository showtimeRepository;
    private final RoomRepository roomRepository;
    private final com.dawn.common.core.service.AuditLogService auditLogService;

    private Map<Long, List<Long>> showtimeIdsByTheater(List<Long> theaterIds) {
        return showtimeRepository.findShowtimeByTheaterIds(theaterIds).stream()
                .collect(Collectors.groupingBy(
                        row -> (Long) row[0],
                        Collectors.mapping(row -> (Long) row[1], Collectors.toList())));
    }

    private Map<Long, Integer> capacityByTheater(List<Long> theaterIds) {
        return roomRepository.sumTotalSeatsByTheaterIds(theaterIds).stream()
                .collect(Collectors.toMap(RoomRepository.TheaterCapacity::getTheaterId,
                        c -> c.getCapacity().intValue()));
    }

    private ResponsePage<TheaterResponse> mapPage(Page<Theater> page) {
        List<Long> theaterIds = page.getContent().stream().map(Theater::getId).toList();
        Map<Long, List<Long>> showtimeIdsByTheater = theaterIds.isEmpty()
                ? Map.of()
                : showtimeIdsByTheater(theaterIds);
        Map<Long, Integer> capacityByTheater = theaterIds.isEmpty()
                ? Map.of()
                : capacityByTheater(theaterIds);
        return ResponsePage.of(page.map(theater ->
                TheaterMappingHelper.map(theater,
                        showtimeIdsByTheater.getOrDefault(theater.getId(), List.of()),
                        capacityByTheater.getOrDefault(theater.getId(), 0))));
    }

    @Override
    @Cacheable(value = THEATER_CACHE)
    public ResponsePage<TheaterResponse> findAll(Pageable pageable) {
        return mapPage(theaterRepository.findByIsActiveTrue(pageable));
    }

    @Override
    @Cacheable(value = THEATER_CACHE,
            key = "'location:' + #location + ':' + #pageable.pageNumber + ':' + #pageable.pageSize + ':' + #pageable.sort")
    public ResponsePage<TheaterResponse> findByLocation(String location, Pageable pageable) {
        log.info("Search theater by location {}", location);
        return mapPage(theaterRepository.findByLocationContainingIgnoreCaseAndIsActiveTrue(location, pageable));
    }

    @Override
    @Cacheable(value = THEATER_CACHE, key = "'id:' + #id")
    public TheaterResponse findOne(Long id) {
        return theaterRepository
                .findByIdAndIsActiveTrue(id)
                .map(theater -> TheaterMappingHelper.map(
                        theater,
                        showtimeRepository.findShowtimeByTheaterId(theater.getId()),
                        capacityByTheater(List.of(theater.getId())).getOrDefault(theater.getId(), 0)))
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.THEATER_NOT_FOUND.format()));
    }

    @Override
    @Transactional
    @CacheEvict(value = THEATER_CACHE, allEntries = true)
    public TheaterResponse create(TheaterRequest request) {
        log.info("Add new theater: {}", request);
        Theater existing = theaterRepository.findByName(request.getName());
        if (existing != null && !existing.getIsActive()) {
            existing.setName(request.getName());
            existing.setLocation(request.getLocation());
            existing.setIsActive(true);
            Theater reactivated = theaterRepository.save(existing);
            auditLogService.record("THEATER_REACTIVATED", "THEATER", reactivated.getId().toString(), null,
                    "INACTIVE", "ACTIVE", "name=" + request.getName(),
                    "SUCCESS", AuditLogService.clientIp(), null, null);
            log.info("Theater reactivated: {}", request.getName());
            return TheaterMappingHelper.map(reactivated, List.of());
        }
        Theater theater = TheaterMappingHelper.map(request);
        return TheaterMappingHelper.map(theaterRepository.save(theater));
    }

    @Override
    @Transactional
    @CacheEvict(value = THEATER_CACHE, allEntries = true)
    public TheaterResponse update(Long id, TheaterRequest theaterDetails) {
        Theater theater = theaterRepository
                .findByIdAndIsActiveTrue(id)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.THEATER_NOT_FOUND.format()));
        theater.setName(theaterDetails.getName());
        theater.setLocation(theaterDetails.getLocation());
        return TheaterMappingHelper.map(theaterRepository.save(theater));
    }

    @Override
    @Transactional
    @CacheEvict(value = THEATER_CACHE, allEntries = true)
    public void remove(Long id) {
        Theater theater = theaterRepository
                .findByIdAndIsActiveTrue(id)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.THEATER_NOT_FOUND.format()));
        theater.setIsActive(false);
        theaterRepository.save(theater);
    }


}
