package com.dawn.ai.ml;

import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Deterministic rule-based cinema anomaly detector (adapted from Auction's RuleBasedDetector, zero LLM cost).
 * Evaluates seat-hoarding/scalper bursts, multi-account voucher abuse, and POS refund anomalies.
 */
@Component
public class CinemaAnomalyDetector {

    public static final String FLAG_SEAT_HOARDING = "SEAT_HOARDING";
    public static final String FLAG_VOUCHER_ABUSE = "VOUCHER_ABUSE";
    public static final String FLAG_POS_REFUND_SPIKE = "POS_REFUND_SPIKE";

    public record SeatHoldMetrics(String subjectId, int holdsLastHour, int completedLastHour, int distinctSeats) {}

    public record VoucherUsageMetrics(String voucherCode, int distinctUsersSameIp, int redemptionsLastHour) {}

    public record PosRefundMetrics(String staffId, int refundsToday, int salesToday) {}

    public List<CinemaAnomalyFlag> evaluate(
            List<SeatHoldMetrics> holds,
            List<VoucherUsageMetrics> vouchers,
            List<PosRefundMetrics> posRefunds,
            Instant detectedAt) {
        List<CinemaAnomalyFlag> flags = new ArrayList<>();

        for (SeatHoldMetrics h : holds) {
            int abandoned = h.holdsLastHour() - h.completedLastHour();
            if (abandoned >= 8 && h.distinctSeats() >= 10) {
                double score = Math.min(1.0, (abandoned / 15.0) * 0.6 + (h.distinctSeats() / 20.0) * 0.4);
                flags.add(flag(FLAG_SEAT_HOARDING, score >= 0.75 ? "HIGH" : "MEDIUM",
                        "USER", h.subjectId(), score,
                        "holds=" + h.holdsLastHour() + ", completed=" + h.completedLastHour()
                                + ", distinctSeats=" + h.distinctSeats(), detectedAt));
            }
        }

        for (VoucherUsageMetrics v : vouchers) {
            if (v.distinctUsersSameIp() >= 4 || v.redemptionsLastHour() >= 25) {
                double score = Math.min(1.0, Math.max(v.distinctUsersSameIp() / 8.0, v.redemptionsLastHour() / 40.0));
                flags.add(flag(FLAG_VOUCHER_ABUSE, score >= 0.75 ? "HIGH" : "MEDIUM",
                        "VOUCHER", v.voucherCode(), score,
                        "distinctUsersSameIp=" + v.distinctUsersSameIp()
                                + ", redemptionsLastHour=" + v.redemptionsLastHour(), detectedAt));
            }
        }

        for (PosRefundMetrics p : posRefunds) {
            double ratio = p.salesToday() <= 0 ? (p.refundsToday() > 0 ? 1.0 : 0.0)
                    : (double) p.refundsToday() / p.salesToday();
            if (p.refundsToday() >= 5 && ratio >= 0.25) {
                double score = Math.min(1.0, ratio);
                flags.add(flag(FLAG_POS_REFUND_SPIKE, ratio >= 0.4 ? "HIGH" : "MEDIUM",
                        "STAFF", p.staffId(), score,
                        "refunds=" + p.refundsToday() + ", sales=" + p.salesToday()
                                + ", ratio=" + String.format("%.2f", ratio), detectedAt));
            }
        }

        return flags;
    }

    private static CinemaAnomalyFlag flag(
            String type, String severity, String subjectType, String subjectId,
            double score, String evidence, Instant detectedAt) {
        return CinemaAnomalyFlag.builder()
                .flagType(type)
                .severity(severity)
                .subjectType(subjectType)
                .subjectId(subjectId)
                .score(Math.round(score * 100.0) / 100.0)
                .evidence(evidence)
                .status("OPEN")
                .detectedAt(detectedAt)
                .build();
    }
}
