package com.dawn.booking.combo.controller;

import com.dawn.booking.combo.dto.request.ReservationCombosRequest;
import com.dawn.booking.combo.dto.response.ComboResponse;
import com.dawn.booking.combo.dto.response.ReservationComboSummary;
import com.dawn.booking.combo.service.ComboService;
import com.dawn.booking.service.ReservationQueryService;
import com.dawn.common.core.dto.response.ResponseObject;
import com.dawn.common.infra.security.SecurityPolicy;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@Tag(name = "Combos", description = "Server-side F&B combo catalog and reservation line items")
@RequiredArgsConstructor
@Validated
public class ComboController {

    private static final String[] STAFF_ROLES = {"STAFF", "MANAGER", "ADMIN", "OWNER"};

    private final ComboService comboService;
    private final ReservationQueryService queryService;
    private final SecurityPolicy securityPolicy;

    @GetMapping("/combos")
    @Operation(summary = "List active popcorn/drink combos")
    public ResponseObject<List<ComboResponse>> listActive() {
        return ResponseObject.success(comboService.listActive());
    }

    @GetMapping("/reservation/{reservationCode}/combos")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Get persisted combos for a reservation (owner or staff)")
    public ResponseObject<ReservationComboSummary> getForReservation(@PathVariable String reservationCode) {
        if (!securityPolicy.hasAnyRole(STAFF_ROLES)) {
            queryService.assertOwnedBy(reservationCode, securityPolicy.requireAuthenticated());
        }
        return ResponseObject.success(comboService.getForReservation(reservationCode));
    }

    @PutMapping("/reservation/{reservationCode}/combos")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Replace persisted combos on a pending hold (server prices strictly)")
    public ResponseObject<ReservationComboSummary> replaceForReservation(
            @PathVariable String reservationCode,
            @Valid @RequestBody ReservationCombosRequest request) {
        Long userId = securityPolicy.requireAuthenticated();
        return ResponseObject.success(comboService.replaceForReservation(reservationCode, userId, request));
    }
}
