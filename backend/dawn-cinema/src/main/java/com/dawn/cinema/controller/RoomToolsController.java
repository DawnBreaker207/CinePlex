package com.dawn.cinema.controller;

import com.dawn.cinema.dto.response.RoomResponse;
import com.dawn.cinema.service.RoomToolsService;
import com.dawn.common.core.constant.security.AuthorizationExpressions;
import com.dawn.common.core.dto.response.ResponseObject;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/rooms")
@Tag(name = "Room Tools", description = "Room presets, cloning, and couple-seat merge/split tools")
@PreAuthorize(AuthorizationExpressions.ROLE_MANAGER)
@RequiredArgsConstructor
@Validated
public class RoomToolsController {

    private final RoomToolsService roomToolsService;

    @GetMapping("/templates")
    @Operation(summary = "List preset room layout templates (SMALL / MEDIUM / LARGE)")
    public ResponseObject<List<RoomToolsService.RoomPreset>> templates() {
        return ResponseObject.success(roomToolsService.listPresets());
    }

    @PostMapping("/{roomId}/clone")
    @Operation(summary = "Clone a room and its active seat layout")
    public ResponseObject<RoomResponse> cloneRoom(@PathVariable Long roomId,
                                                  @Valid @RequestBody CloneRequest request) {
        return ResponseObject.created(roomToolsService.cloneRoom(roomId, request.name()));
    }

    @PostMapping("/{roomId}/seats/merge")
    @Operation(summary = "Convert two adjacent seats into COUPLE seats")
    public ResponseObject<String> mergeSeats(@PathVariable Long roomId,
                                             @Valid @RequestBody SeatPairRequest request) {
        roomToolsService.mergeCoupleSeats(roomId, request.leftSeatId(), request.rightSeatId());
        return ResponseObject.success("Merged");
    }

    @PostMapping("/{roomId}/seats/split")
    @Operation(summary = "Split COUPLE seats back to NORMAL seats")
    public ResponseObject<String> splitSeats(@PathVariable Long roomId,
                                             @Valid @RequestBody SeatPairRequest request) {
        roomToolsService.splitCoupleSeats(roomId, request.leftSeatId(), request.rightSeatId());
        return ResponseObject.success("Split");
    }

    public record CloneRequest(@NotBlank String name) {
    }

    public record SeatPairRequest(@NotNull Long leftSeatId, @NotNull Long rightSeatId) {
    }
}
