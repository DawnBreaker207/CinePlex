package com.dawn.ai.controller;

import com.dawn.ai.service.RecommendationService;
import com.dawn.catalog.dto.response.MovieResponse;
import com.dawn.common.core.dto.response.ResponseObject;
import com.dawn.common.core.utils.SecurityUtils;
import io.github.resilience4j.ratelimiter.annotation.RateLimiter;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/ai")
@RequiredArgsConstructor
public class RecommendationController {

    private final RecommendationService recommendationService;

    @GetMapping("/recommendations")
    @RateLimiter(name = "limit")
    public ResponseObject<List<MovieResponse>> recommend(
            @RequestParam(required = false) Integer limit) {
        // Never accept userId from query params (prevents anonymous IDOR on watch history).
        Long currentUserId = SecurityUtils.getCurrentUserId();
        return ResponseObject.success(recommendationService.recommend(currentUserId, limit));
    }
}
