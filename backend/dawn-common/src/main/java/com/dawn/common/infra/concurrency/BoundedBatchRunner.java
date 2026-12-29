package com.dawn.common.infra.concurrency;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Bounded concurrent batch pipeline for Java 21 combining Virtual Threads,
 * {@link Semaphore} backpressure, sealed outcomes, and single-pass {@link Collectors#teeing}.
 */
public final class BoundedBatchRunner {

    private BoundedBatchRunner() {
    }

    public sealed interface ItemOutcome<I, R> permits Succeeded, Failed {
    }

    public record Succeeded<I, R>(I item, R value) implements ItemOutcome<I, R> {
    }

    public record Failed<I, R>(I item, Throwable error) implements ItemOutcome<I, R> {
    }

    public record BatchSummary<I, R>(List<R> values, List<Failed<I, R>> failures) {
        public BatchSummary {
            values = values == null ? List.of() : List.copyOf(values);
            failures = failures == null ? List.of() : List.copyOf(failures);
        }

        public boolean hasFailures() {
            return !failures.isEmpty();
        }

        public int totalCount() {
            return values.size() + failures.size();
        }
    }

    public static <I, R> BatchSummary<I, R> run(
            List<I> items, int batchSize, int maxConcurrency, Function<I, R> task) {
        if (batchSize < 1) {
            throw new IllegalArgumentException("batchSize must be >= 1");
        }
        if (maxConcurrency < 1) {
            throw new IllegalArgumentException("maxConcurrency must be >= 1");
        }
        if (items == null || items.isEmpty()) {
            return new BatchSummary<>(List.of(), List.of());
        }

        List<List<I>> batches = partition(items, batchSize);
        Semaphore gate = new Semaphore(maxConcurrency);
        List<CompletableFuture<List<ItemOutcome<I, R>>>> futures;
        try (ExecutorService exec = Executors.newVirtualThreadPerTaskExecutor()) {
            futures = batches.stream()
                    .map(batch -> CompletableFuture.supplyAsync(() -> executeBatch(batch, gate, task), exec))
                    .toList();
            CompletableFuture.allOf(futures.toArray(CompletableFuture[]::new)).join();
        }

        return futures.stream()
                .flatMap(f -> f.join().stream())
                .collect(Collectors.teeing(
                        Collectors.filtering(
                                (ItemOutcome<I, R> o) -> o instanceof Succeeded<?, ?>,
                                Collectors.mapping(
                                        (ItemOutcome<I, R> o) -> ((Succeeded<I, R>) o).value(),
                                        Collectors.<R>toList())),
                        Collectors.filtering(
                                (ItemOutcome<I, R> o) -> o instanceof Failed<?, ?>,
                                Collectors.mapping(
                                        (ItemOutcome<I, R> o) -> (Failed<I, R>) o,
                                        Collectors.<Failed<I, R>>toList())),
                        BatchSummary<I, R>::new));
    }

    private static <I> List<List<I>> partition(List<I> items, int batchSize) {
        List<List<I>> result = new ArrayList<>();
        for (int i = 0; i < items.size(); i += batchSize) {
            result.add(items.subList(i, Math.min(items.size(), i + batchSize)));
        }
        return result;
    }

    private static <I, R> List<ItemOutcome<I, R>> executeBatch(
            List<I> batch, Semaphore gate, Function<I, R> task) {
        try {
            gate.acquire();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return batch.stream()
                    .<ItemOutcome<I, R>>map(item -> new Failed<>(item, e))
                    .toList();
        }
        try {
            return batch.stream()
                    .map(item -> {
                        try {
                            return (ItemOutcome<I, R>) new Succeeded<I, R>(item, task.apply(item));
                        } catch (RuntimeException ex) {
                            return (ItemOutcome<I, R>) new Failed<I, R>(item, ex);
                        }
                    })
                    .toList();
        } finally {
            gate.release();
        }
    }
}
