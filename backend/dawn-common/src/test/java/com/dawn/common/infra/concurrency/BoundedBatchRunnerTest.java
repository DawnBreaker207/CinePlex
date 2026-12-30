package com.dawn.common.infra.concurrency;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class BoundedBatchRunnerTest {

    @Test
    void run_separatesSucceededAndFailedOutcomes() {
        BoundedBatchRunner.BatchSummary<Integer, Integer> summary = BoundedBatchRunner.run(
                List.of(1, 2, 3, 4, 5),
                2,
                2,
                i -> {
                    if (i == 3) {
                        throw new IllegalStateException("boom");
                    }
                    return i * 10;
                });

        assertThat(summary.values()).containsExactlyInAnyOrder(10, 20, 40, 50);
        assertThat(summary.failures()).hasSize(1);
        assertThat(summary.failures().getFirst().item()).isEqualTo(3);
        assertThat(summary.hasFailures()).isTrue();
        assertThat(summary.totalCount()).isEqualTo(5);
    }
}
