package com.dawn.common.core.fraud;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class FraudDecisionEngineTest {

    @Test
    void approvesCleanActivity() {
        var result = FraudDecisionEngine.evaluate(List.of(
                new FraudDecisionEngine.CancelledOrdersSignal(1),
                new FraudDecisionEngine.FailedVouchersSignal(2),
                new FraudDecisionEngine.HoldBurstSignal(1),
                new FraudDecisionEngine.SharedIpSignal(2)
        ));
        assertThat(result.decision()).isEqualTo(FraudDecisionEngine.Decision.APPROVE);
        assertThat(result.totalScore()).isZero();
        assertThat(result.reasons()).isEmpty();
    }

    @Test
    void flagsModerateRisk() {
        var result = FraudDecisionEngine.evaluate(List.of(
                new FraudDecisionEngine.FailedVouchersSignal(5)
        ));
        assertThat(result.decision()).isEqualTo(FraudDecisionEngine.Decision.FLAGGED);
        assertThat(result.reasons()).containsExactly("failed_voucher_attempts_5");
    }

    @Test
    void softBlocksElevatedRisk() {
        var result = FraudDecisionEngine.evaluate(List.of(
                new FraudDecisionEngine.CancelledOrdersSignal(5),
                new FraudDecisionEngine.SharedIpSignal(5)
        ));
        assertThat(result.decision()).isEqualTo(FraudDecisionEngine.Decision.SOFT_BLOCK);
        assertThat(result.totalScore()).isEqualTo(55);
        assertThat(result.reasons()).containsExactly("cancelled_orders_5", "shared_ip_accounts_5");
    }

    @Test
    void hardBlocksScalperBurst() {
        var result = FraudDecisionEngine.evaluate(List.of(
                new FraudDecisionEngine.HoldBurstSignal(10),
                new FraudDecisionEngine.CancelledOrdersSignal(3)
        ));
        assertThat(result.decision()).isEqualTo(FraudDecisionEngine.Decision.HARD_BLOCK);
        assertThat(result.totalScore()).isEqualTo(85);
    }
}
