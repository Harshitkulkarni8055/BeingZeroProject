package com.matchbook.benchmark;

import java.util.List;

/**
 * One benchmark size from the project brief.
 *
 * @param events      total number of events in the stream
 * @param activeScale number of resting orders that the book should grow to
 */
public record BenchmarkSize(int events, int activeScale) {

    public static final List<BenchmarkSize> ALL = List.of(
            new BenchmarkSize(10_000, 1_000),
            new BenchmarkSize(50_000, 10_000),
            new BenchmarkSize(100_000, 25_000),
            new BenchmarkSize(500_000, 100_000),
            new BenchmarkSize(1_000_000, 200_000));
}
