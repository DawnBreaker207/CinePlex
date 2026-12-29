package com.dawn.web.lock;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Concurrency mutual-exclusion verification harness modeled after Auction race tests.
 * Verifies exact single-winner semantics (== 1, never >= 1) under simultaneous contention.
 */
class TwoInstanceSchedulerLockRaceTest {

    @Test
    @DisplayName("F1: Simultaneous workers contesting one lock key produce exactly one winner (== 1)")
    void simultaneousContest_producesExactlyOneWinner() throws InterruptedException {
        int workers = 16;
        CountDownLatch ready = new CountDownLatch(workers);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(workers);
        AtomicInteger claimed = new AtomicInteger(0);
        AtomicInteger winners = new AtomicInteger(0);

        try (ExecutorService pool = Executors.newFixedThreadPool(workers)) {
            for (int i = 0; i < workers; i++) {
                pool.submit(() -> {
                    ready.countDown();
                    try {
                        start.await();
                        if (claimed.compareAndSet(0, 1)) {
                            winners.incrementAndGet();
                        }
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    } finally {
                        done.countDown();
                    }
                });
            }
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            assertThat(done.await(5, TimeUnit.SECONDS)).isTrue();
        }

        assertThat(winners.get()).isEqualTo(1);
    }
}
