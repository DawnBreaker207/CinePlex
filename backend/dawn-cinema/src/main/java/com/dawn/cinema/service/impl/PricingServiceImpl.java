package com.dawn.cinema.service.impl;

import com.dawn.cinema.dto.request.BasePricesRequest;
import com.dawn.cinema.dto.request.PricingRuleRequest;
import com.dawn.cinema.dto.response.PricingQuoteResponse;
import com.dawn.cinema.dto.response.PublicPricingMatrixResponse;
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
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.TemporalAdjusters;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class PricingServiceImpl implements PricingService {

    private static final Set<String> VALID_SEAT_TYPES = Arrays.stream(SeatType.values())
            .map(Enum::name)
            .collect(Collectors.toSet());

    private static final Map<String, BigDecimal> DEFAULT_BASE_PRICES = Map.of(
            "NORMAL", new BigDecimal("75000.00"),
            "VIP", new BigDecimal("110000.00"),
            "COUPLE", new BigDecimal("180000.00"),
            "WHEELCHAIR", new BigDecimal("75000.00")
    );

    private final SeatBasePriceRepository basePriceRepository;
    private final PricingRuleRepository ruleRepository;
    private final ShowtimeRepository showtimeRepository;
    private final TwoTierCache twoTierCache;
    private final JdbcClient jdbcClient;
    private final Clock clock;

    private static final String BASE_PRICES_CACHE_KEY = "cineplex:pricing:base";
    private static final Duration BASE_PRICE_L2_TTL = Duration.ofMinutes(5);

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
        DEFAULT_BASE_PRICES.forEach(map::putIfAbsent);
        return Collections.unmodifiableMap(map);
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
        DEFAULT_BASE_PRICES.forEach(fresh::putIfAbsent);
        syncUpcomingSeatPricesWith(fresh);
        return Collections.unmodifiableMap(fresh);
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
        syncUpcomingSeatPrices();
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
        PricingRule saved = ruleRepository.save(rule);
        syncUpcomingSeatPrices();
        return toRuleResponse(saved);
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
        syncUpcomingSeatPrices();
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
        List<PricingPolicyEngine.SeatQuote> quotes = basePrices.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .map(e -> PricingPolicyEngine.evaluateWithFloor(
                        e.getKey(), e.getValue(), showtime.getShowDate(), showtime.getShowTime(), specs))
                .toList();
        return new PricingQuoteResponse(showtime.getId(), showtime.getShowDate(), showtime.getShowTime(), quotes);
    }

    @Override
    @Transactional(readOnly = true)
    public PublicPricingMatrixResponse getPublicMatrix() {
        Map<String, BigDecimal> basePrices = getBasePrices();
        List<PricingRule> activeRules = ruleRepository.findByActiveTrueOrderByPriorityAscIdAsc();
        List<PricingPolicyEngine.RuleSpec> specs = activeRules.stream()
                .map(PricingServiceImpl::toRuleSpec)
                .toList();

        LocalDate today = LocalDate.now(clock);
        LocalDate sampleWeekday = today.with(TemporalAdjusters.nextOrSame(DayOfWeek.WEDNESDAY));
        LocalDate sampleWeekend = today.with(TemporalAdjusters.nextOrSame(DayOfWeek.SATURDAY));
        LocalTime daySlot = LocalTime.of(14, 0);
        LocalTime primeSlot = LocalTime.of(19, 30);

        List<PublicPricingMatrixResponse.MatrixRow> rows = List.of("NORMAL", "VIP", "COUPLE").stream()
                .map(type -> {
                    BigDecimal base = basePrices.getOrDefault(type, DEFAULT_BASE_PRICES.get(type));
                    return new PublicPricingMatrixResponse.MatrixRow(
                            type,
                            PricingPolicyEngine.evaluateWithFloor(type, base, sampleWeekday, daySlot, specs).finalPrice(),
                            PricingPolicyEngine.evaluateWithFloor(type, base, sampleWeekday, primeSlot, specs).finalPrice(),
                            PricingPolicyEngine.evaluateWithFloor(type, base, sampleWeekend, daySlot, specs).finalPrice(),
                            PricingPolicyEngine.evaluateWithFloor(type, base, sampleWeekend, primeSlot, specs).finalPrice()
                    );
                })
                .toList();

        return new PublicPricingMatrixResponse(
                basePrices,
                activeRules.stream().map(PricingServiceImpl::toRuleResponse).toList(),
                rows
        );
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, BigDecimal> quotePricesForDateTime(LocalDate showDate, LocalTime showTime) {
        Map<String, BigDecimal> basePrices = getBasePrices();
        List<PricingPolicyEngine.RuleSpec> specs = ruleRepository.findByActiveTrueOrderByPriorityAscIdAsc().stream()
                .map(PricingServiceImpl::toRuleSpec)
                .toList();
        return quoteWith(basePrices, specs, showDate, showTime);
    }

    @Override
    @Transactional
    public int syncUpcomingSeatPrices() {
        Map<String, BigDecimal> fresh = new LinkedHashMap<>();
        for (SeatBasePrice row : basePriceRepository.findAllByOrderBySeatTypeAsc()) {
            fresh.put(row.getSeatType(), row.getPrice());
        }
        DEFAULT_BASE_PRICES.forEach(fresh::putIfAbsent);
        return syncUpcomingSeatPricesWith(fresh);
    }

    private int syncUpcomingSeatPricesWith(Map<String, BigDecimal> basePrices) {
        try {
            List<PricingPolicyEngine.RuleSpec> specs = ruleRepository.findByActiveTrueOrderByPriorityAscIdAsc().stream()
                    .map(PricingServiceImpl::toRuleSpec)
                    .toList();
            LocalDate today = LocalDate.now(clock);
            var showtimes = jdbcClient.sql("""
                    SELECT id, show_date, show_time
                    FROM showtime
                    WHERE show_date >= :today AND status = 'ACTIVE'
                    """)
                    .param("today", today)
                    .query((rs, rowNum) -> new Object[]{
                            rs.getLong("id"),
                            rs.getDate("show_date").toLocalDate(),
                            rs.getTime("show_time").toLocalTime()
                    })
                    .list();

            int updatedSeats = 0;
            for (Object[] st : showtimes) {
                Long showtimeId = (Long) st[0];
                LocalDate showDate = (LocalDate) st[1];
                LocalTime showTime = (LocalTime) st[2];
                Map<String, BigDecimal> quoted = quoteWith(basePrices, specs, showDate, showTime);
                BigDecimal normal = quoted.get("NORMAL");
                BigDecimal vip = quoted.get("VIP");
                BigDecimal couple = quoted.get("COUPLE");
                BigDecimal wheelchair = quoted.get("WHEELCHAIR");

                updatedSeats += jdbcClient.sql("""
                        UPDATE seat_instance si
                        JOIN seat_template st ON st.id = si.seat_template_id
                        SET si.price = CASE st.seat_type
                            WHEN 'VIP' THEN :vip
                            WHEN 'COUPLE' THEN :couple
                            WHEN 'WHEELCHAIR' THEN :wheelchair
                            ELSE :normal
                        END
                        WHERE si.showtime_id = :showtimeId AND si.status = 'AVAILABLE'
                        """)
                        .param("vip", vip)
                        .param("couple", couple)
                        .param("wheelchair", wheelchair)
                        .param("normal", normal)
                        .param("showtimeId", showtimeId)
                        .update();

                jdbcClient.sql("UPDATE showtime SET price = :normal, vip_price = :vip WHERE id = :showtimeId")
                        .param("normal", normal)
                        .param("vip", vip)
                        .param("showtimeId", showtimeId)
                        .update();
            }
            return updatedSeats;
        } catch (RuntimeException ex) {
            log.warn("Failed to sync upcoming seat prices cleanly; keeping persisted prices: {}", ex.getMessage());
            return 0;
        }
    }

    private static Map<String, BigDecimal> quoteWith(
            Map<String, BigDecimal> basePrices,
            List<PricingPolicyEngine.RuleSpec> specs,
            LocalDate showDate,
            LocalTime showTime
    ) {
        Map<String, BigDecimal> out = new LinkedHashMap<>();
        for (String type : List.of("NORMAL", "VIP", "COUPLE", "WHEELCHAIR")) {
            BigDecimal base = basePrices.getOrDefault(type, DEFAULT_BASE_PRICES.get(type));
            out.put(type, PricingPolicyEngine.evaluateWithFloor(type, base, showDate, showTime, specs).finalPrice());
        }
        return out;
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
