package com.dawn.ai.controller;

import com.dawn.ai.ml.CinemaAnomalyFlag;
import com.dawn.ai.ml.CustomerDemandClusterer;
import com.dawn.ai.service.CinemaAnalyticsService;
import com.dawn.common.core.constant.security.AuthorizationExpressions;
import com.dawn.common.core.dto.response.ResponseObject;
import com.dawn.common.core.dto.response.ResponsePage;
import io.github.resilience4j.ratelimiter.annotation.RateLimiter;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/ai")
@PreAuthorize(AuthorizationExpressions.CAN_VIEW_REPORTS)
@RequiredArgsConstructor
public class CinemaAnalyticsController {

    private final CinemaAnalyticsService analyticsService;

    @GetMapping("/flags")
    @RateLimiter(name = "limit")
    public ResponseObject<ResponsePage<CinemaAnomalyFlag>> listFlags(
            @RequestParam(required = false) String status,
            Pageable pageable) {
        return ResponseObject.success(analyticsService.listFlags(status, pageable));
    }

    @GetMapping("/analytics/segments")
    @RateLimiter(name = "limit")
    public ResponseObject<List<CustomerDemandClusterer.SegmentSummary>> getSegments(
            @RequestParam(defaultValue = "4") int k) {
        return ResponseObject.success(analyticsService.getSegments(k));
    }
}
