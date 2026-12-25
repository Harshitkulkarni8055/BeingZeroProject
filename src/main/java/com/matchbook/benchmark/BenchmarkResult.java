package com.matchbook.benchmark;

import java.util.List;

/**
 * One line of the final report: one engine at one size, averaged over all its runs.
 *
 * <p>The fastest and slowest runs are kept too. If they are far apart, something else was
 * using the computer and the average should not be trusted.
 */
record BenchmarkResult(BenchmarkSize size, String engine, int runs,
        double totalMillis, double fastestMillis, double slowestMillis,
        double insertNanos, double matchNanos, double cancelNanos,
        double memoryMegabytes, StreamStatistics statistics) {

    static BenchmarkResult average(BenchmarkSize size, String engine, List<OrderEvent> events,
            List<EngineRun> runs, StreamStatistics statistics) {
        long matches = events.stream().filter(e -> e.type() == EventType.MARKETABLE).count();
        long cancels = events.stream().filter(e -> e.type() == EventType.CANCEL).count();
        long inserts = events.size() - matches - cancels;
        return new BenchmarkResult(size, engine, runs.size(),
                runs.stream().mapToLong(EngineRun::totalNanos).average().orElseThrow() / 1e6,
                runs.stream().mapToLong(EngineRun::totalNanos).min().orElseThrow() / 1e6,
                runs.stream().mapToLong(EngineRun::totalNanos).max().orElseThrow() / 1e6,
                runs.stream().mapToLong(EngineRun::insertNanos).average().orElseThrow() / inserts,
                runs.stream().mapToLong(EngineRun::matchNanos).average().orElseThrow() / matches,
                runs.stream().mapToLong(EngineRun::cancelNanos).average().orElseThrow() / cancels,
                runs.stream().mapToLong(EngineRun::memoryBytes).average().orElseThrow()
                        / (1024 * 1024),
                statistics);
    }

    /** Average time per event, over all event types. */
    double latencyNanos() {
        return totalMillis * 1e6 / size.events();
    }

    double eventsPerSecond() {
        return size.events() / (totalMillis / 1e3);
    }
}
