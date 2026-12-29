package com.dawn.booking.controller;

import com.dawn.booking.combo.dto.request.CounterComboOrderRequest;
import com.dawn.booking.dto.response.BoxOfficeDayResponse;
import com.dawn.booking.combo.dto.response.ComboOrderResponse;
import com.dawn.booking.dto.response.ReservationResponse;
import com.dawn.booking.combo.service.ComboOrderService;
import com.dawn.booking.service.CounterOpsService;
import com.dawn.common.core.constant.AuthorizationExpressions;
import com.dawn.common.core.dto.response.ResponseObject;
import com.dawn.common.core.model.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/staff")
@Tag(name = "Counter Operations", description = "Walk-in combo sales, pickup queue, ticket collect & day summary")
@PreAuthorize(AuthorizationExpressions.CAN_MANAGE_CONTENT)
@RequiredArgsConstructor
@Validated
public class CounterOpsController {

    private final ComboOrderService comboOrderService;
    private final CounterOpsService counterOpsService;

    @PostMapping("/combo-orders")
    @Operation(summary = "Sell walk-in combos at counter (immediately collected)")
    public ResponseObject<ComboOrderResponse> sellCombo(@Valid @RequestBody CounterComboOrderRequest request,
                                                        Authentication authentication) {
        AuthenticatedUser staff = (AuthenticatedUser) authentication.getPrincipal();
        return ResponseObject.created(comboOrderService.counterSell(request, staff));
    }

    @GetMapping("/combo-orders/pending")
    @Operation(summary = "List confirmed combo orders awaiting counter pickup")
    public ResponseObject<List<ComboOrderResponse>> pendingComboOrders(
            @RequestParam(required = false) String q) {
        return ResponseObject.success(comboOrderService.listPendingPickups(q));
    }

    @PostMapping("/combo-orders/{orderCode}/collect")
    @Operation(summary = "Mark a combo order as collected at counter")
    public ResponseObject<ComboOrderResponse> collectCombo(@PathVariable String orderCode,
                                                           Authentication authentication) {
        AuthenticatedUser staff = (AuthenticatedUser) authentication.getPrincipal();
        return ResponseObject.success(comboOrderService.collect(orderCode, staff));
    }

    @GetMapping("/orders/lookup")
    @Operation(summary = "Lookup reservation by reservation code or ticket ID (TK-{id})")
    public ResponseObject<ReservationResponse> lookupOrder(@RequestParam String code) {
        return ResponseObject.success(counterOpsService.lookupByCode(code));
    }

    @GetMapping("/orders/search")
    @Operation(summary = "Search up to 20 recent reservations (last 30 days) by customer phone number")
    public ResponseObject<List<ReservationResponse>> searchOrdersByPhone(@RequestParam String phone) {
        return ResponseObject.success(counterOpsService.searchByPhone(phone));
    }

    @GetMapping("/boxoffice/day")
    @Operation(summary = "Counter sales and ticket collection summary for a date")
    public ResponseObject<BoxOfficeDayResponse> boxOfficeDay(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return ResponseObject.success(counterOpsService.getBoxOfficeDay(date));
    }

    @GetMapping("/showtimes/{id}/impact")
    @Operation(summary = "Preview affected reservations and paid total before canceling a showtime")
    public ResponseObject<CounterOpsService.ShowtimeCancelImpact> showtimeCancelImpact(@PathVariable Long id) {
        return ResponseObject.success(counterOpsService.getShowtimeCancelImpact(id));
    }
}
