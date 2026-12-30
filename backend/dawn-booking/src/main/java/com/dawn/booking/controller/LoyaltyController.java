package com.dawn.booking.controller;

import com.dawn.booking.service.LoyaltyService;
import com.dawn.common.core.dto.response.ResponseObject;
import com.dawn.common.core.model.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/loyalty")
@Tag(name = "Loyalty", description = "Customer loyalty points balance, tier & redemptions (BL-08)")
@PreAuthorize("isAuthenticated()")
@RequiredArgsConstructor
public class LoyaltyController {

    private final LoyaltyService loyaltyService;

    @GetMapping("/me")
    @Operation(summary = "Get current user's loyalty balance, tier and recent point transactions")
    public ResponseObject<LoyaltyService.LoyaltySummary> me(Authentication authentication) {
        AuthenticatedUser user = (AuthenticatedUser) authentication.getPrincipal();
        return ResponseObject.success(loyaltyService.getSummary(user.getId()));
    }

    @PostMapping("/redeem")
    @Operation(summary = "Redeem loyalty points from current user's account")
    public ResponseObject<LoyaltyService.LoyaltySummary> redeem(
            @Valid @RequestBody LoyaltyService.RedeemRequest request,
            Authentication authentication) {
        AuthenticatedUser user = (AuthenticatedUser) authentication.getPrincipal();
        return ResponseObject.success(loyaltyService.redeem(user.getId(), request));
    }
}
