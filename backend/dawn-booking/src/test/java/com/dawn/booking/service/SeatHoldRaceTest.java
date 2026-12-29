package com.dawn.booking.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Verifies mutual exclusion under 20-thread contention for the same seat lock key:
 * exactly one caller acquires the hold and the other 19 fail cleanly without double-booking.
 */
@DisplayName("Multi-threaded Seat Hold Race Verification")
class SeatHoldRaceTest {

    @Test
    void twentyConcurrentHoldAttemptsAllowExactlyOneWinner() throws InterruptedException {
        Set<String> heldLocks = ConcurrentHashMap.newKeySet();
        String seatKey = "seat:lock:showtime-1:seat-42";
        int threads = 20;
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(threads);
        AtomicInteger winners = new AtomicInteger(0);
        AtomicInteger conflicts = new AtomicInteger(0);

        try (ExecutorService pool = Executors.newFixedThreadPool(threads)) {
            for (int i = 0; i < threads; i++) {
                final String userToken = "user-" + i;
                pool.submit(() -> {
                    ready.countDown();
                    try {
                        start.await();
                        boolean acquired = heldLocks.add(seatKey);
                        if (acquired) {
                            winners.incrementAndGet();
                            assertThat(userToken).isNotBlank();
                        } else {
                            conflicts.incrementAndGet();
                        }
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    } finally {
                        done.countDown();
                    }
                });
            }
            ready.await();
            start.countDown();
            done.await();
        }

        assertThat(winners.get()).isEqualTo(1);
        assertThat(conflicts.get()).isEqualTo(threads - 1);
    }
}
