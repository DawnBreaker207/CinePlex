package com.dawn.cinema.service;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PricingPolicyEngineTest {

    @Test
    void evaluate_appliesMatchingFixedAndPercentRulesInPriorityOrder() {
        List<PricingPolicyEngine.RuleSpec> rules = List.of(
                new PricingPolicyEngine.RuleSpec(
                        1L, "Evening +20%", null, LocalTime.of(18, 0), LocalTime.of(23, 0), null,
                        new PricingPolicyEngine.Percent(new BigDecimal("20")), 10),
                new PricingPolicyEngine.RuleSpec(
                        2L, "Holiday +15k", null, null, null, LocalDate.of(2027, 1, 1),
                        new PricingPolicyEngine.Fixed(new BigDecimal("15000")), 20),
                new PricingPolicyEngine.RuleSpec(
                        3L, "Monday -10k (ignored)", 1, null, null, null,
                        new PricingPolicyEngine.Fixed(new BigDecimal("-10000")), 5)
        );

        PricingPolicyEngine.SeatQuote quote = PricingPolicyEngine.evaluate(
                "NORMAL", new BigDecimal("100000.00"),
                LocalDate.of(2027, 1, 1), LocalTime.of(19, 30), rules);

        assertThat(quote.appliedRules()).hasSize(2);
        assertThat(quote.finalPrice()).isEqualByComparingTo("135000.00");
    }

    @Test
    void evaluate_clampsNegativeTotalToZero() {
        List<PricingPolicyEngine.RuleSpec> rules = List.of(
                new PricingPolicyEngine.RuleSpec(
                        1L, "Promo -200k", null, null, null, null,
                        new PricingPolicyEngine.Fixed(new BigDecimal("-200000")), 1)
        );

        PricingPolicyEngine.SeatQuote quote = PricingPolicyEngine.evaluate(
                "NORMAL", new BigDecimal("75000.00"),
                LocalDate.of(2026, 12, 29), LocalTime.of(10, 0), rules);

        assertThat(quote.finalPrice()).isEqualByComparingTo("0.00");
    }

    @Test
    void evaluateWithFloor_neverDropsBelowHalfBaseOrMinFloor() {
        List<PricingPolicyEngine.RuleSpec> rules = List.of(
                new PricingPolicyEngine.RuleSpec(
                        1L, "Deep Discount -80%", null, null, null, null,
                        new PricingPolicyEngine.Percent(new BigDecimal("-80")), 1)
        );

        PricingPolicyEngine.SeatQuote vipQuote = PricingPolicyEngine.evaluateWithFloor(
                "VIP", new BigDecimal("110000.00"),
                LocalDate.of(2026, 12, 30), LocalTime.of(10, 0), rules);
        assertThat(vipQuote.finalPrice()).isEqualByComparingTo("55000.00");

        PricingPolicyEngine.SeatQuote normalQuote = PricingPolicyEngine.evaluateWithFloor(
                "NORMAL", new BigDecimal("60000.00"),
                LocalDate.of(2026, 12, 30), LocalTime.of(10, 0), rules);
        assertThat(normalQuote.finalPrice()).isEqualByComparingTo("35000.00");
    }
}
