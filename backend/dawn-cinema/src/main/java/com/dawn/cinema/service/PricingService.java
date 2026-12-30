package com.dawn.cinema.service;

import com.dawn.cinema.dto.request.BasePricesRequest;
import com.dawn.cinema.dto.request.PricingRuleRequest;
import com.dawn.cinema.dto.response.PricingQuoteResponse;
import com.dawn.cinema.dto.response.PublicPricingMatrixResponse;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;

public interface PricingService {
    Map<String, BigDecimal> getBasePrices();

    Map<String, BigDecimal> updateBasePrices(BasePricesRequest request);

    List<PricingQuoteResponse.RuleResponse> listRules();

    PricingQuoteResponse.RuleResponse createRule(PricingRuleRequest request);

    PricingQuoteResponse.RuleResponse updateRule(Long id, PricingRuleRequest request);

    void deleteRule(Long id);

    PricingQuoteResponse quoteForShowtime(Long showtimeId);

    PublicPricingMatrixResponse getPublicMatrix();

    Map<String, BigDecimal> quotePricesForDateTime(LocalDate showDate, LocalTime showTime);

    int syncUpcomingSeatPrices();
}
