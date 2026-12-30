package com.dawn.booking.controller;

import com.dawn.booking.service.CashflowLedgerService;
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
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

@RestController
@RequestMapping("/staff/cashflow")
@Tag(name = "Cashflow Ledger", description = "Unified cashflow breakdown and shift cash reconciliation (BL-13)")
@PreAuthorize(AuthorizationExpressions.CAN_MANAGE_CONTENT)
@RequiredArgsConstructor
public class CashflowLedgerController {

    private final CashflowLedgerService cashflowLedgerService;

    @GetMapping
    @Operation(summary = "Get daily cashflow breakdown by payment method and recent shift closes")
    public ResponseObject<CashflowLedgerService.CashflowSummary> summary(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return ResponseObject.success(cashflowLedgerService.getSummary(date));
    }

    @PostMapping("/close")
    @Operation(summary = "Close a shift with counted cash and compute variance")
    public ResponseObject<CashflowLedgerService.ShiftCloseDto> close(
            @Valid @RequestBody CashflowLedgerService.ShiftCloseRequest request,
            Authentication authentication) {
        AuthenticatedUser staff = (AuthenticatedUser) authentication.getPrincipal();
        return ResponseObject.created(cashflowLedgerService.closeShift(request, staff));
    }
}
