package com.dawn.booking.controller;

import com.dawn.booking.service.VerifiedReviewService;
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
@RequestMapping("/movies/{movieId}/reviews")
@Tag(name = "Verified Reviews", description = "Verified movie reviews limited to customers who watched the film")
@RequiredArgsConstructor
public class VerifiedReviewController {

    private final VerifiedReviewService reviewService;

    @GetMapping
    @Operation(summary = "List active verified reviews and average rating for a movie")
    public ResponseObject<VerifiedReviewService.MovieReviewsSummary> list(@PathVariable Long movieId) {
        return ResponseObject.success(reviewService.listForMovie(movieId));
    }

    @GetMapping("/eligibility")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Check whether the current user can leave a verified review")
    public ResponseObject<VerifiedReviewService.ReviewEligibility> eligibility(
            @PathVariable Long movieId,
            Authentication authentication) {
        AuthenticatedUser user = (AuthenticatedUser) authentication.getPrincipal();
        return ResponseObject.success(reviewService.checkEligibility(movieId, user.getId()));
    }

    @PostMapping
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Submit a verified review (1-5 stars) for a movie the user has watched")
    public ResponseObject<VerifiedReviewService.MovieReviewDto> create(
            @PathVariable Long movieId,
            @Valid @RequestBody VerifiedReviewService.CreateReviewRequest request,
            Authentication authentication) {
        AuthenticatedUser user = (AuthenticatedUser) authentication.getPrincipal();
        return ResponseObject.created(reviewService.create(movieId, user.getId(), request));
    }
}
