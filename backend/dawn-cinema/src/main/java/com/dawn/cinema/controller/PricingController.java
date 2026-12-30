package com.dawn.cinema.controller;

import com.dawn.cinema.dto.request.BasePricesRequest;
import com.dawn.cinema.dto.request.PricingRuleRequest;
import com.dawn.cinema.dto.response.PricingQuoteResponse;
import com.dawn.cinema.dto.response.PublicPricingMatrixResponse;
import com.dawn.cinema.service.PricingService;
import com.dawn.common.core.constant.AuthorizationExpressions;
import com.dawn.common.core.dto.response.ResponseObject;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@RestController
@Tag(name = "Pricing", description = "Global seat base prices, dynamic pricing rules, and showtime quote preview")
@RequiredArgsConstructor
@Validated
public class PricingController {

    private final PricingService pricingService;

    @GetMapping("/pricing")
    @Operation(summary = "Public base seat prices")
    public ResponseObject<Map<String, BigDecimal>> publicBasePrices(
            HttpServletResponse response) {
        response.setHeader(HttpHeaders.CACHE_CONTROL,
                "public, max-age=30, stale-while-revalidate=60");
        return ResponseObject.success(pricingService.getBasePrices());
    }

    @GetMapping("/pricing/matrix")
    @Operation(summary = "Public dynamic pricing matrix and active rules")
    public ResponseObject<PublicPricingMatrixResponse> publicMatrix(
            HttpServletResponse response) {
        response.setHeader(HttpHeaders.CACHE_CONTROL,
                "public, max-age=30, stale-while-revalidate=60");
        return ResponseObject.success(pricingService.getPublicMatrix());
    }

    @GetMapping("/pricing/quote")
    @Operation(summary = "Preview dynamic ticket prices for a showtime")
    public ResponseObject<PricingQuoteResponse> quote(@RequestParam Long showtimeId) {
        return ResponseObject.success(pricingService.quoteForShowtime(showtimeId));
    }

    @GetMapping("/admin/pricing/base")
    @PreAuthorize(AuthorizationExpressions.CAN_MANAGE_PRICING)
    @Operation(summary = "Get base seat prices (admin)")
    public ResponseObject<Map<String, BigDecimal>> getBasePrices() {
        return ResponseObject.success(pricingService.getBasePrices());
    }

    @PutMapping("/admin/pricing/base")
    @PreAuthorize(AuthorizationExpressions.CAN_MANAGE_PRICING)
    @Operation(summary = "Update global base seat prices")
    public ResponseObject<Map<String, BigDecimal>> updateBasePrices(@Valid @RequestBody BasePricesRequest request) {
        return ResponseObject.success(pricingService.updateBasePrices(request));
    }

    @GetMapping("/admin/pricing/rules")
    @PreAuthorize(AuthorizationExpressions.CAN_MANAGE_PRICING)
    @Operation(summary = "List all pricing rules")
    public ResponseObject<List<PricingQuoteResponse.RuleResponse>> listRules() {
        return ResponseObject.success(pricingService.listRules());
    }

    @PostMapping("/admin/pricing/rules")
    @PreAuthorize(AuthorizationExpressions.CAN_MANAGE_PRICING)
    @Operation(summary = "Create a pricing rule")
    public ResponseObject<PricingQuoteResponse.RuleResponse> createRule(@Valid @RequestBody PricingRuleRequest request) {
        return ResponseObject.created(pricingService.createRule(request));
    }

    @PutMapping("/admin/pricing/rules/{id}")
    @PreAuthorize(AuthorizationExpressions.CAN_MANAGE_PRICING)
    @Operation(summary = "Update a pricing rule")
    public ResponseObject<PricingQuoteResponse.RuleResponse> updateRule(@PathVariable Long id,
                                                                        @Valid @RequestBody PricingRuleRequest request) {
        return ResponseObject.success(pricingService.updateRule(id, request));
    }

    @DeleteMapping("/admin/pricing/rules/{id}")
    @PreAuthorize(AuthorizationExpressions.CAN_MANAGE_PRICING)
    @Operation(summary = "Deactivate a pricing rule (soft-delete)")
    public ResponseObject<Void> deleteRule(@PathVariable Long id) {
        pricingService.deleteRule(id);
        return ResponseObject.success(null);
    }
}
