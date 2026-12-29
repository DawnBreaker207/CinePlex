package com.dawn.cinema.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * Pure Policy Engine (zero I/O) computing seat ticket prices from base prices + active rules.
 * Uses Java 21 sealed types and exhaustive switch expressions.
 */
public final class PricingPolicyEngine {

    private static final BigDecimal MIN_FLOOR_VND = new BigDecimal("35000");
    private static final BigDecimal MIN_FLOOR_RATIO = new BigDecimal("0.50");

    private PricingPolicyEngine() {
    }

    public sealed interface Adjustment permits Fixed, Percent {
    }

    public record Fixed(BigDecimal amount) implements Adjustment {
    }

    public record Percent(BigDecimal percent) implements Adjustment {
    }

    public record RuleSpec(
            Long id,
            String name,
            Integer dayOfWeek,
            LocalTime startTime,
            LocalTime endTime,
            LocalDate specificDate,
            Adjustment adjustment,
            int priority
    ) {
    }

    public record AppliedRule(Long ruleId, String name, String kind, BigDecimal value, BigDecimal delta) {
    }

    public record SeatQuote(String seatType, BigDecimal basePrice, List<AppliedRule> appliedRules, BigDecimal finalPrice) {
    }

    public static SeatQuote evaluate(
            String seatType,
            BigDecimal basePrice,
            LocalDate showDate,
            LocalTime showTime,
            List<RuleSpec> rules
    ) {
        List<RuleSpec> matched = rules.stream()
                .filter(r -> matches(r, showDate, showTime))
                .sorted(Comparator.comparingInt(RuleSpec::priority).thenComparing(r -> r.id() == null ? 0L : r.id()))
                .toList();

        BigDecimal running = basePrice;
        List<AppliedRule> applied = new ArrayList<>(matched.size());
        for (RuleSpec rule : matched) {
            BigDecimal delta = switch (rule.adjustment()) {
                case Fixed fixed -> fixed.amount();
                case Percent percent -> basePrice
                        .multiply(percent.percent())
                        .divide(BigDecimal.valueOf(100), 0, RoundingMode.HALF_UP);
            };
            String kind = switch (rule.adjustment()) {
                case Fixed ignored -> "FIXED";
                case Percent ignored -> "PERCENT";
            };
            BigDecimal value = switch (rule.adjustment()) {
                case Fixed fixed -> fixed.amount();
                case Percent percent -> percent.percent();
            };
            running = running.add(delta);
            applied.add(new AppliedRule(rule.id(), rule.name(), kind, value, delta));
        }
        if (running.compareTo(BigDecimal.ZERO) < 0) {
            running = BigDecimal.ZERO;
        }
        return new SeatQuote(seatType, basePrice, applied, running.setScale(2, RoundingMode.HALF_UP));
    }

    /**
     * Evaluates dynamic price with a fail-safe floor: never drops below max(35,000 VND, 50% of basePrice).
     */
    public static SeatQuote evaluateWithFloor(
            String seatType,
            BigDecimal basePrice,
            LocalDate showDate,
            LocalTime showTime,
            List<RuleSpec> rules
    ) {
        SeatQuote raw = evaluate(seatType, basePrice, showDate, showTime, rules);
        BigDecimal halfBase = basePrice.multiply(MIN_FLOOR_RATIO).setScale(0, RoundingMode.HALF_UP);
        BigDecimal floor = basePrice.compareTo(MIN_FLOOR_VND) >= 0 ? halfBase.max(MIN_FLOOR_VND) : halfBase;
        if (raw.finalPrice().compareTo(floor) < 0) {
            return new SeatQuote(seatType, basePrice, raw.appliedRules(), floor.setScale(2, RoundingMode.HALF_UP));
        }
        return raw;
    }

    public static List<SeatQuote> evaluateAll(
            Map<String, BigDecimal> basePrices,
            LocalDate showDate,
            LocalTime showTime,
            List<RuleSpec> rules
    ) {
        return basePrices.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .map(e -> evaluate(e.getKey(), e.getValue(), showDate, showTime, rules))
                .toList();
    }

    private static boolean matches(RuleSpec rule, LocalDate date, LocalTime time) {
        if (rule.specificDate() != null) {
            if (!rule.specificDate().equals(date)) {
                return false;
            }
        } else if (rule.dayOfWeek() != null && date.getDayOfWeek().getValue() != rule.dayOfWeek()) {
            return false;
        }

        if (rule.startTime() != null && time.isBefore(rule.startTime())) {
            return false;
        }
        if (rule.endTime() != null && time.isAfter(rule.endTime())) {
            return false;
        }
        return true;
    }
}
