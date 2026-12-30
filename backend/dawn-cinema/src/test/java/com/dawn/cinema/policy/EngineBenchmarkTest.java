package com.dawn.cinema.policy;

import com.dawn.cinema.dto.response.SeatResponse;
import com.dawn.cinema.service.PricingPolicyEngine;
import com.dawn.common.core.constant.SeatStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Lightweight throughput sanity benchmark (inspired by Warehouse/InventoryDomainBenchmark)
 * verifying pure engines stay sub-millisecond with zero I/O or allocation blow-ups.
 */
@DisplayName("Pure Policy Engine throughput benchmarks")
class EngineBenchmarkTest {

    @Test
    void seatSuggestionEngineHandles1000CallsUnderBudget() {
        List<SeatResponse> hall = new ArrayList<>(120);
        for (int r = 0; r < 10; r++) {
            String row = String.valueOf((char) ('A' + r));
            for (int c = 1; c <= 12; c++) {
                hall.add(SeatResponse.builder()
                        .id((long) (r * 12 + c))
                        .seatNumber(row + c)
                        .seatType(r >= 5 && r <= 7 ? "VIP" : "NORMAL")
                        .status((c == 4 || c == 9) ? SeatStatus.BOOKED : SeatStatus.AVAILABLE)
                        .build());
            }
        }
        // Warmup
        for (int i = 0; i < 100; i++) {
            SeatSuggestionEngine.suggest(hall, 2, 3);
        }
        long startNs = System.nanoTime();
        for (int i = 0; i < 1000; i++) {
            var res = SeatSuggestionEngine.suggest(hall, 2, 3);
            assertThat(res).isNotEmpty();
        }
        long elapsedMs = (System.nanoTime() - startNs) / 1_000_000;
        assertThat(elapsedMs).as("1000 SeatSuggestionEngine calls (ms)").isLessThan(1500);
    }

    @Test
    void pricingPolicyEngineHandles5000QuotesUnderBudget() {
        var happyDay = new PricingPolicyEngine.RuleSpec(
                1L, "Happy Day", 2, null, null, null,
                new PricingPolicyEngine.Fixed(new BigDecimal("-15000")), 100);
        var primeTime = new PricingPolicyEngine.RuleSpec(
                2L, "Prime", null, LocalTime.of(18, 0), LocalTime.of(22, 0), null,
                new PricingPolicyEngine.Percent(new BigDecimal("15")), 90);
        var rules = List.of(happyDay, primeTime);
        var basePrice = new BigDecimal("110000");
        var date = LocalDate.of(2026, 12, 29);
        var time = LocalTime.of(19, 30);

        for (int i = 0; i < 200; i++) {
            PricingPolicyEngine.evaluate("VIP", basePrice, date, time, rules);
        }
        long startNs = System.nanoTime();
        for (int i = 0; i < 5000; i++) {
            var q = PricingPolicyEngine.evaluate("VIP", basePrice, date, time, rules);
            assertThat(q.finalPrice()).isPositive();
        }
        long elapsedMs = (System.nanoTime() - startNs) / 1_000_000;
        assertThat(elapsedMs).as("5000 PricingPolicyEngine quotes (ms)").isLessThan(1000);
    }
}
