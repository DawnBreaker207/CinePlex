package com.dawn.common.core.fraud;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure, zero-I/O 4-tier anti-abuse / scalper decision engine (no DB or Redis calls).
 * Inspired by Fraud-Detection's tiered decision pattern:
 * APPROVE -> FLAGGED -> SOFT_BLOCK -> HARD_BLOCK, with explainable reasons[] for dawn-ai.
 */
public final class FraudDecisionEngine {

    private FraudDecisionEngine() {
    }

    public enum Decision {
        APPROVE,
        FLAGGED,
        SOFT_BLOCK,
        HARD_BLOCK
    }

    public sealed interface RiskSignal permits CancelledOrdersSignal, FailedVouchersSignal, HoldBurstSignal, SharedIpSignal {
        int score();

        String reasonCode();
    }

    public record CancelledOrdersSignal(int countInWindow) implements RiskSignal {
        @Override
        public int score() {
            if (countInWindow >= 8) return 60;
            if (countInWindow >= 5) return 35;
            if (countInWindow >= 3) return 15;
            return 0;
        }

        @Override
        public String reasonCode() {
            return "cancelled_orders_" + countInWindow;
        }
    }

    public record FailedVouchersSignal(int attemptsInWindow) implements RiskSignal {
        @Override
        public int score() {
            if (attemptsInWindow >= 10) return 50;
            if (attemptsInWindow >= 5) return 25;
            return 0;
        }

        @Override
        public String reasonCode() {
            return "failed_voucher_attempts_" + attemptsInWindow;
        }
    }

    public record HoldBurstSignal(int holdsPerMinute) implements RiskSignal {
        @Override
        public int score() {
            if (holdsPerMinute >= 10) return 70;
            if (holdsPerMinute >= 6) return 40;
            if (holdsPerMinute >= 4) return 20;
            return 0;
        }

        @Override
        public String reasonCode() {
            return "hold_burst_" + holdsPerMinute;
        }
    }

    public record SharedIpSignal(int distinctAccountsOnIp) implements RiskSignal {
        @Override
        public int score() {
            if (distinctAccountsOnIp >= 10) return 45;
            if (distinctAccountsOnIp >= 5) return 20;
            return 0;
        }

        @Override
        public String reasonCode() {
            return "shared_ip_accounts_" + distinctAccountsOnIp;
        }
    }

    public record Assessment(Decision decision, int totalScore, List<String> reasons) {
    }

    public static Assessment evaluate(List<RiskSignal> signals) {
        if (signals == null || signals.isEmpty()) {
            return new Assessment(Decision.APPROVE, 0, List.of());
        }
        int total = 0;
        List<String> reasons = new ArrayList<>();
        for (RiskSignal signal : signals) {
            int s = switch (signal) {
                case CancelledOrdersSignal c -> c.score();
                case FailedVouchersSignal v -> v.score();
                case HoldBurstSignal h -> h.score();
                case SharedIpSignal ip -> ip.score();
            };
            if (s > 0) {
                total += s;
                reasons.add(signal.reasonCode());
            }
        }
        Decision decision;
        if (total >= 80) {
            decision = Decision.HARD_BLOCK;
        } else if (total >= 50) {
            decision = Decision.SOFT_BLOCK;
        } else if (total >= 20) {
            decision = Decision.FLAGGED;
        } else {
            decision = Decision.APPROVE;
        }
        return new Assessment(decision, total, List.copyOf(reasons));
    }
}
