package com.dawn.cinema.controller;

import com.dawn.cinema.dto.request.SeatRequest;
import com.dawn.cinema.dto.response.SeatResponse;
import com.dawn.cinema.service.SeatReadQueryService;
import com.dawn.cinema.service.SeatService;
import com.dawn.cinema.policy.SeatSuggestionEngine;
import com.dawn.common.core.constant.security.AuthorizationExpressions;
import com.dawn.common.core.dto.response.ResponseObject;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/seats")
@Tag(name = "Seats", description = "Operations related to seat")
@RequiredArgsConstructor
@Slf4j
public class SeatController {

    private final SeatService seatService;
    private final SeatReadQueryService seatReadQueryService;

    @GetMapping("/showtime/{showtimeId}")
    @Operation(summary = "Get all seats for a showtime", description = "Returns all seats for a specific showtime")
    public ResponseObject<List<SeatResponse>> getByShowtime(@PathVariable Long showtimeId) {
        log.debug("Fetching seats for showtime id: {}", showtimeId);
        List<SeatResponse> fast = seatReadQueryService.findSeatsFast(showtimeId);
        if (!fast.isEmpty()) {
            return ResponseObject.success(fast);
        }
        return ResponseObject.success(seatService.getByShowtime(showtimeId));
    }

    @GetMapping("/showtime/{showtimeId}/available")
    @Operation(summary = "Get available seats for a showtime", description = "Returns available seats for a specific showtime")
    public ResponseObject<List<SeatResponse>> getAvailableSeatsByShowtime(@PathVariable Long showtimeId) {
        log.info("Fetching available seats for showtime id: {}", showtimeId);
        return ResponseObject.success(seatService.getAvailableSeatByShowtime(showtimeId));
    }

    @GetMapping("/showtime/{showtimeId}/suggest")
    @Operation(summary = "Suggest adjacent seats for a showtime", description = "Returns best contiguous available seat blocks minimizing orphan single-seat gaps")
    public ResponseObject<List<SeatSuggestionEngine.SeatSuggestion>> suggestSeats(
            @PathVariable Long showtimeId,
            @RequestParam(defaultValue = "2") int count,
            @RequestParam(defaultValue = "3") int limit) {
        int clampedCount = Math.max(1, Math.min(count, 8));
        int clampedLimit = Math.max(1, Math.min(limit, 10));
        List<SeatResponse> seats = seatReadQueryService.findSeatsFast(showtimeId);
        if (seats.isEmpty()) {
            seats = seatService.getByShowtime(showtimeId);
        }
        return ResponseObject.success(
                SeatSuggestionEngine.suggest(seats, clampedCount, clampedLimit)
        );
    }

    @PostMapping("/showtime/{showtimeId}/create")
    @PreAuthorize(AuthorizationExpressions.ROLE_ADMIN_OR_OWNER)
    @Operation(summary = "Create seat for a showtime", description = "Manually create seats for a specific showtime (Admin only)")
    public ResponseObject<List<SeatResponse>> createSeatsForShowtime(@PathVariable Long showtimeId) {
        log.info("Manually creating seats for showtime id: {}", showtimeId);
        return ResponseObject.success(seatService.getAvailableSeatByShowtime(showtimeId));
    }

    @GetMapping("/reservation/showtime/{showtimeId}")
    public ResponseObject<List<SeatResponse>> findAllSeatByShowtimeId(@PathVariable Long showtimeId) {
        return ResponseObject.success(seatService.findAllByShowtimeId(showtimeId));
    }


    @PostMapping("/saveAll")
    @PreAuthorize(AuthorizationExpressions.ROLE_ADMIN_OR_OWNER)
    public ResponseObject<Void> saveAllSeat(@RequestBody @Valid List<SeatRequest> seats) {
        seatService.saveAllSeat(seats);
        return ResponseObject.deleted();
    }
}
