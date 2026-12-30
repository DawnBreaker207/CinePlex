package com.dawn.common.core.utils;

import lombok.extern.slf4j.Slf4j;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Defers side effects that live outside the database (Redis, SSE broadcasts, emails, locks)
 * until the surrounding transaction has finished.
 * <p>
 * Doing them inside the transaction is wrong in both directions: if the commit later fails, the
 * Redis keys are already gone and the email already sent, describing a state that never existed.
 * Without an active transaction the action runs immediately, so callers need no special casing.
 */
@Slf4j
public final class AfterCommit {

    private AfterCommit() {
    }

    /** Runs {@code action} only if the current transaction commits. Failures are logged, never thrown. */
    public static void run(String description, Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    runSafely(description, action);
                }
            });
        } else {
            runSafely(description, action);
        }
    }

    /** Runs {@code action} when the current transaction ends, whether it committed or rolled back. */
    public static void always(String description, Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    runSafely(description, action);
                }
            });
        } else {
            runSafely(description, action);
        }
    }

    private static void runSafely(String description, Runnable action) {
        try {
            action.run();
        } catch (RuntimeException e) {
            // The transaction is already committed: a failed side effect must not turn a
            // successful request into an error. Log loudly so it can be repaired.
            log.error("Post-commit action failed: {}", description, e);
        }
    }
}
