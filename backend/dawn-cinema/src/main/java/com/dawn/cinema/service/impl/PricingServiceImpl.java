package com.dawn.cinema.service.impl;

import com.dawn.cinema.dto.request.BasePricesRequest;
import com.dawn.cinema.dto.request.PricingRuleRequest;
import com.dawn.cinema.dto.response.PricingQuoteResponse;
import com.dawn.cinema.model.PricingRule;
import com.dawn.cinema.model.SeatBasePrice;
import com.dawn.cinema.model.Showtime;
import com.dawn.cinema.repository.PricingRuleRepository;
import com.dawn.cinema.repository.SeatBasePriceRepository;
import com.dawn.cinema.repository.ShowtimeRepository;
import com.dawn.cinema.service.PricingPolicyEngine;
import com.dawn.cinema.service.PricingService;
import com.dawn.common.core.utils.AfterCommit;
import com.dawn.common.infra.redis.service.TwoTierCache;
import com.dawn.common.core.annotation.AuditLog;
import com.dawn.common.core.constant.ErrorCode;
import com.dawn.common.core.constant.LogConstant;
import com.dawn.common.core.constant.SeatType;
import com.dawn.common.core.exception.ApiException;
import com.dawn.common.core.exception.wrapper.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class PricingServiceImpl implements PricingService {

    private static final Set<String> VALID_SEAT_TYPES = Arrays.stream(SeatType.values())
            .map(Enum::name)
            .collect(Collectors.toSet());

    private final SeatBasePriceRepository basePriceRepository;
    private final PricingRuleRepository ruleRepository;
    private final ShowtimeRepository showtimeRepository;
    private final TwoTierCache twoTierCache;
    private final Clock clock;

    private static final String BASE_PRICES_CACHE_KEY = "cineplex:pricing:base";
    private static final java.time.Duration BASE_PRICE_L2_TTL = java.time.Duration.ofMinutes(5);

    public record BasePriceEntry(String seatType, BigDecimal price) {}

    @Override
    public Map<String, BigDecimal> getBasePrices() {
        BasePriceEntry[] entries = twoTierCache.getOrLoad(
                BASE_PRICES_CACHE_KEY,
                BasePriceEntry[].class,
                BASE_PRICE_L2_TTL,
                () -> basePriceRepository.findAllByOrderBySeatTypeAsc().stream()
                        .map(row -> new BasePriceEntry(row.getSeatType(), row.getPrice()))
                        .toArray(BasePriceEntry[]::new)
        ).orElseGet(() -> new BasePriceEntry[0]);
        Map<String, BigDecimal> map = new LinkedHashMap<>();
        for (BasePriceEntry entry : entries) {
            map.put(entry.seatType(), entry.price());
        }
        return java.util.Collections.unmodifiableMap(map);
    }

    @Override
    @Transactional
    @AuditLog(action = LogConstant.Action.PRICING_BASE_UPDATE, entity = LogConstant.Entity.SEAT_BASE_PRICE,
            metadata = "'UPDATE_BASE_PRICES'")
    public Map<String, BigDecimal> updateBasePrices(BasePricesRequest request) {
        Instant now = clock.instant();
        for (Map.Entry<String, BigDecimal> entry : request.prices().entrySet()) {
            String type = entry.getKey().trim().toUpperCase(Locale.ROOT);
            if (!VALID_SEAT_TYPES.contains(type)) {
                throw new ApiException(HttpStatus.BAD_REQUEST, ErrorCode.SEAT_TYPE_INVALID.format(type));
            }
            if (entry.getValue() == null || entry.getValue().compareTo(BigDecimal.ZERO) <= 0) {
                throw new ApiException(HttpStatus.BAD_REQUEST, ErrorCode.INVALID_PRICE_CONFIG.format());
            }
            basePriceRepository.save(new SeatBasePrice(type, entry.getValue(), now));
        }
        AfterCommit.run("evict-base-prices", () -> twoTierCache.evict(BASE_PRICES_CACHE_KEY));
        Map<String, BigDecimal> fresh = new LinkedHashMap<>();
        for (SeatBasePrice row : basePriceRepository.findAllByOrderBySeatTypeAsc()) {
            fresh.put(row.getSeatType(), row.getPrice());
        }
        return java.util.Collections.unmodifiableMap(fresh);
    }

    @Override
    @Transactional(readOnly = true)
    public List<PricingQuoteResponse.RuleResponse> listRules() {
        return ruleRepository.findAllByOrderByPriorityAscIdAsc().stream()
                .map(PricingServiceImpl::toRuleResponse)
                .toList();
    }

    @Override
    @Transactional
    @AuditLog(action = LogConstant.Action.PRICING_RULE_CREATE, entity = LogConstant.Entity.PRICING_RULE,
            entityClass = PricingRule.class, metadata = "'CREATE name=' + #request.name()")
    public PricingQuoteResponse.RuleResponse createRule(PricingRuleRequest request) {
        validateTimeRange(request);
        PricingRule saved = ruleRepository.save(PricingRule.builder()
                .name(request.name().trim())
                .dayOfWeek(request.dayOfWeek())
                .startTime(request.startTime())
                .endTime(request.endTime())
                .specificDate(request.specificDate())
                .adjustKind(PricingRule.AdjustKind.valueOf(request.adjustKind().trim().toUpperCase(Locale.ROOT)))
                .adjustValue(request.adjustValue())
                .priority(request.priority() != null ? request.priority() : 100)
                .active(request.active() == null || request.active())
                .build());
        return toRuleResponse(saved);
    }

    @Override
    @Transactional
    @AuditLog(action = LogConstant.Action.PRICING_RULE_UPDATE, entity = LogConstant.Entity.PRICING_RULE,
            entityId = "#id", entityClass = PricingRule.class, metadata = "'UPDATE name=' + #request.name()")
    public PricingQuoteResponse.RuleResponse updateRule(Long id, PricingRuleRequest request) {
        validateTimeRange(request);
        PricingRule rule = ruleRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.PRICING_RULE_NOT_FOUND.format()));
        rule.setName(request.name().trim());
        rule.setDayOfWeek(request.dayOfWeek());
        rule.setStartTime(request.startTime());
        rule.setEndTime(request.endTime());
        rule.setSpecificDate(request.specificDate());
        rule.setAdjustKind(PricingRule.AdjustKind.valueOf(request.adjustKind().trim().toUpperCase(Locale.ROOT)));
        rule.setAdjustValue(request.adjustValue());
        if (request.priority() != null) {
            rule.setPriority(request.priority());
        }
        if (request.active() != null) {
            rule.setActive(request.active());
        }
        return toRuleResponse(ruleRepository.save(rule));
    }

    @Override
    @Transactional
    @AuditLog(action = LogConstant.Action.PRICING_RULE_DELETE, entity = LogConstant.Entity.PRICING_RULE,
            entityId = "#id", entityClass = PricingRule.class, metadata = "'DELETE'")
    public void deleteRule(Long id) {
        PricingRule rule = ruleRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.PRICING_RULE_NOT_FOUND.format()));
        rule.setActive(false);
        ruleRepository.save(rule);
    }

    @Override
    @Transactional(readOnly = true)
    public PricingQuoteResponse quoteForShowtime(Long showtimeId) {
        Showtime showtime = showtimeRepository.findById(showtimeId)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.SHOWTIME_NOT_FOUND.format()));
        Map<String, BigDecimal> basePrices = getBasePrices();
        List<PricingPolicyEngine.RuleSpec> specs = ruleRepository.findByActiveTrueOrderByPriorityAscIdAsc().stream()
                .map(PricingServiceImpl::toRuleSpec)
                .toList();
        List<PricingPolicyEngine.SeatQuote> quotes = PricingPolicyEngine.evaluateAll(
                basePrices, showtime.getShowDate(), showtime.getShowTime(), specs);
        return new PricingQuoteResponse(showtime.getId(), showtime.getShowDate(), showtime.getShowTime(), quotes);
    }

    private static void validateTimeRange(PricingRuleRequest req) {
        if (req.startTime() != null && req.endTime() != null && req.endTime().isBefore(req.startTime())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, ErrorCode.INVALID_PRICE_CONFIG.format());
        }
    }

    private static PricingPolicyEngine.RuleSpec toRuleSpec(PricingRule r) {
        PricingPolicyEngine.Adjustment adj = switch (r.getAdjustKind()) {
            case FIXED -> new PricingPolicyEngine.Fixed(r.getAdjustValue());
            case PERCENT -> new PricingPolicyEngine.Percent(r.getAdjustValue());
        };
        return new PricingPolicyEngine.RuleSpec(
                r.getId(), r.getName(), r.getDayOfWeek(), r.getStartTime(),
                r.getEndTime(), r.getSpecificDate(), adj, r.getPriority());
    }

    private static PricingQuoteResponse.RuleResponse toRuleResponse(PricingRule r) {
        return new PricingQuoteResponse.RuleResponse(
                r.getId(), r.getName(), r.getDayOfWeek(), r.getStartTime(),
                r.getEndTime(), r.getSpecificDate(), r.getAdjustKind().name(),
                r.getAdjustValue(), r.getPriority(), r.getActive());
    }
}
