package com.dawn.booking.controller;

import com.dawn.booking.service.WaitlistService;
import com.dawn.common.core.constant.AuthorizationExpressions;
import com.dawn.common.core.dto.response.ResponseObject;
import com.dawn.common.core.model.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@Tag(name = "Waitlist", description = "Sold-out showtime waitlist (BL-11)")
@RequiredArgsConstructor
public class WaitlistController {

    private final WaitlistService waitlistService;

    @PostMapping("/waitlist/showtimes/{showtimeId}")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Join waitlist for a sold-out showtime")
    public ResponseObject<WaitlistService.WaitlistDto> join(
            @PathVariable Long showtimeId,
            @RequestBody(required = false) WaitlistService.JoinRequest request,
            Authentication authentication) {
        AuthenticatedUser user = (AuthenticatedUser) authentication.getPrincipal();
        return ResponseObject.created(waitlistService.join(showtimeId, request, user));
    }

    @DeleteMapping("/waitlist/showtimes/{showtimeId}")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Leave waitlist for a showtime")
    public ResponseObject<Void> leave(@PathVariable Long showtimeId, Authentication authentication) {
        AuthenticatedUser user = (AuthenticatedUser) authentication.getPrincipal();
        waitlistService.leave(showtimeId, user);
        return ResponseObject.deleted();
    }

    @GetMapping("/waitlist/me")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "List current user's active waitlist entries")
    public ResponseObject<List<WaitlistService.WaitlistDto>> mine(Authentication authentication) {
        AuthenticatedUser user = (AuthenticatedUser) authentication.getPrincipal();
        return ResponseObject.success(waitlistService.listMine(user.getId()));
    }

    @GetMapping("/staff/waitlist/showtimes/{showtimeId}")
    @PreAuthorize(AuthorizationExpressions.CAN_MANAGE_CONTENT)
    @Operation(summary = "List waiting customers for a showtime (Staff/Manager/Admin)")
    public ResponseObject<List<WaitlistService.WaitlistDto>> byShowtime(@PathVariable Long showtimeId) {
        return ResponseObject.success(waitlistService.listByShowtime(showtimeId));
    }
}
