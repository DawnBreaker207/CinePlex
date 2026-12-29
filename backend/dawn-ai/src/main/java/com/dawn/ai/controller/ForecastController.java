package com.dawn.ai.controller;

import com.dawn.ai.dto.DailyForecast;
import com.dawn.ai.dto.InsightResponse;
import com.dawn.ai.service.ForecastService;
import com.dawn.ai.service.InsightService;
import com.dawn.common.core.constant.security.AuthorizationExpressions;
import com.dawn.common.core.dto.response.ResponseObject;
import io.github.resilience4j.ratelimiter.annotation.RateLimiter;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/ai")
@PreAuthorize(AuthorizationExpressions.CAN_VIEW_REPORTS)
@RequiredArgsConstructor
public class ForecastController {

    private final ForecastService forecastService;
    private final InsightService insightService;

    @GetMapping("/forecast/revenue")
    @RateLimiter(name = "limit")
    public ResponseObject<List<DailyForecast>> forecastRevenue(
            @RequestParam(required = false) Integer days) {
        return ResponseObject.success(forecastService.forecastRevenue(days));
    }

    @GetMapping("/insights")
    @RateLimiter(name = "limit")
    public ResponseObject<List<InsightResponse>> insights() {
        return ResponseObject.success(insightService.insights());
    }
}
