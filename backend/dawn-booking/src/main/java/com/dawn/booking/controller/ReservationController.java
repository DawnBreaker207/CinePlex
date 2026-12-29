package com.dawn.booking.controller;

import com.dawn.booking.api.BookingModuleApi;
import com.dawn.booking.dto.request.CounterSaleRequest;
import com.dawn.booking.dto.request.ReservationFilterRequest;
import com.dawn.booking.dto.request.ReservationHoldSeatRequest;
import com.dawn.booking.dto.request.ReservationInitRequest;
import com.dawn.booking.dto.request.ReservationUserRequest;
import com.dawn.booking.dto.response.ReservationInitResponse;
import com.dawn.booking.dto.response.ReservationResponse;
import com.dawn.booking.dto.response.SseDTO;
import com.dawn.booking.dto.response.UserReservationResponse;
import com.dawn.booking.dto.response.VoucherDiscountDTO;
import com.dawn.booking.service.CheckInService;
import com.dawn.booking.service.CounterOpsService;
import com.dawn.booking.service.CounterSaleService;
import com.dawn.booking.service.ReservationLifecycleService;
import com.dawn.booking.service.ReservationQueryService;
import com.dawn.booking.service.SeatHoldService;
import com.dawn.booking.service.VoucherApplicationService;
import com.dawn.common.core.constant.security.AuthorizationExpressions;
import com.dawn.common.core.dto.response.ResponseObject;
import com.dawn.common.core.dto.response.ResponsePage;
import com.dawn.common.core.model.AuthenticatedUser;
import com.dawn.common.infra.security.SecurityPolicy;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Reservation endpoints.
 * <p>
 * The acting user always comes from the authenticated principal, never from the request body,
 * and every endpoint addressed by reservation code checks ownership (staff may read any).
 * There is deliberately no "confirm" endpoint: a reservation is confirmed only by the
 * payment-completed event, never by a client claiming it paid.
 */
@RestController
@RequestMapping("/reservation")
@Tag(name = "Reservation", description = "Operations related to reservation")
@RequiredArgsConstructor
@Validated
public class ReservationController {

    private static final String[] STAFF_ROLES = {"STAFF", "MANAGER", "ADMIN", "OWNER"};

    private final ReservationQueryService queryService;
    private final ReservationLifecycleService lifecycleService;
    private final CheckInService checkInService;
    private final CounterOpsService counterOpsService;
    private final CounterSaleService counterSaleService;
    private final SeatHoldService seatHoldService;
    private final VoucherApplicationService voucherApplicationService;
    private final BookingModuleApi bookingApi;
    private final SecurityPolicy securityPolicy;

    @GetMapping("")
    @PreAuthorize(AuthorizationExpressions.CAN_VIEW_REPORTS)
    @Operation(summary = "List reservations with filters (admin)")
    public ResponseObject<ResponsePage<ReservationResponse>> getAll(@ModelAttribute ReservationFilterRequest o, Pageable pageable) {
        return ResponseObject.success(queryService.findAll(o, pageable));
    }

    @GetMapping("/{reservationCode}")
    @Operation(summary = "Get one reservation (owner or staff)")
    public ResponseObject<ReservationResponse> getOne(@PathVariable String reservationCode) {
        if (!securityPolicy.hasAnyRole(STAFF_ROLES)) {
            queryService.assertOwnedBy(reservationCode, securityPolicy.requireAuthenticated());
        }
        return ResponseObject.success(queryService.findByCode(reservationCode));
    }

    @GetMapping("/me")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Bookings of the current user")
    public ResponseObject<ResponsePage<UserReservationResponse>> getAllByUser(@ModelAttribute ReservationUserRequest request,
                                                                              Pageable pageable) {
        request.setUserId(securityPolicy.requireAuthenticated());
        return ResponseObject.success(queryService.findByUser(request, pageable));
    }

    @PostMapping("/{reservationCode}/voucher")
    @Operation(summary = "Apply a voucher to the current hold")
    public ResponseObject<VoucherDiscountDTO> applyVoucher(@PathVariable String reservationCode, @RequestParam String code) {
        queryService.assertOwnedBy(reservationCode, securityPolicy.requireAuthenticated());
        return ResponseObject.success(voucherApplicationService.applyVoucher(reservationCode, code));
    }

    @GetMapping("/{reservationCode}/restore")
    @Operation(summary = "Resume a live hold (e.g. after a page reload)")
    public ResponseObject<ReservationInitResponse> restoreReservation(@PathVariable String reservationCode) {
        queryService.assertOwnedBy(reservationCode, securityPolicy.requireAuthenticated());
        return ResponseObject.success(seatHoldService.resumeReservation(reservationCode));
    }

    @PostMapping("/init")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Open a hold for a showtime and return its code")
    public ResponseObject<ReservationInitResponse> reservationInit(@Valid @RequestBody ReservationInitRequest request) {
        request.setUserId(securityPolicy.requireAuthenticated());
        return ResponseObject.success(seatHoldService.initReservation(request));
    }

    @PostMapping("/seatHold")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Replace the seats held by a reservation")
    public ResponseObject<Void> reservationHoldSeat(@Valid @RequestBody ReservationHoldSeatRequest request) {
        request.setUserId(securityPolicy.requireAuthenticated());
        seatHoldService.holdSeats(request);
        return ResponseObject.success(null);
    }

    @PostMapping("/{reservationCode}/checkin")
    @PreAuthorize("hasAnyRole('STAFF','MANAGER','ADMIN','OWNER')")
    @Operation(summary = "Single-use entry check at the gate")
    public ResponseObject<ReservationResponse> reservationCheckIn(@PathVariable String reservationCode) {
        return ResponseObject.success(checkInService.checkIn(reservationCode));
    }

    @PostMapping("/{reservationCode}/collect")
    @PreAuthorize("hasAnyRole('STAFF','MANAGER','ADMIN','OWNER')")
    @Operation(summary = "Confirm paper ticket handover at the counter")
    public ResponseObject<ReservationResponse> collectTickets(@PathVariable String reservationCode,
                                                              Authentication authentication) {
        AuthenticatedUser staff = (AuthenticatedUser) authentication.getPrincipal();
        return ResponseObject.success(counterOpsService.collectTickets(reservationCode, staff));
    }

    @PostMapping("/staff/counter-sale")
    @PreAuthorize("hasAnyRole('STAFF','MANAGER','ADMIN','OWNER')")
    @Operation(summary = "Box-office sale, confirmed immediately")
    public ResponseObject<ReservationResponse> counterSale(@Valid @RequestBody CounterSaleRequest request,
                                                           Authentication authentication) {
        AuthenticatedUser staff = (AuthenticatedUser) authentication.getPrincipal();
        return ResponseObject.created(counterSaleService.sell(request, staff));
    }

    @PostMapping("/{reservationCode}/cancel")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Abandon your own unpaid hold")
    public ResponseObject<Void> reservationCancel(@PathVariable String reservationCode) {
        lifecycleService.cancelByCustomer(reservationCode, securityPolicy.requireAuthenticated());
        return ResponseObject.success(null);
    }

    @GetMapping("/showtimes/{showtimeId}/locked-seats")
    public List<SseDTO> getLockedSeats(@PathVariable Long showtimeId) {
        return bookingApi.findLockedSeatsByShowtime(showtimeId);
    }
}
