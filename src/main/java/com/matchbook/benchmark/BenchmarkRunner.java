package com.matchbook.benchmark;

import com.matchbook.engine.MatchingEngine;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Runs every engine on the same streams, and rejects the results if the engines disagree. */
final class BenchmarkRunner {

    static final long SEED = 42;

    // Java first runs code slowly and compiles the busy parts to fast machine code later.
    // These unmeasured runs let that happen before we start measuring.
    private static final BenchmarkSize WARM_UP_SIZE = new BenchmarkSize(20_000, 4_000);

    private final Map<String, Supplier<MatchingEngine>> engines;
    private final Consumer<String> progress;

    /**
     * @param engines  how to create each engine, by name; every run gets a new engine
     * @param progress receives messages, because large sizes can take minutes
     */
    BenchmarkRunner(Map<String, Supplier<MatchingEngine>> engines, Consumer<String> progress) {
        this.engines = new LinkedHashMap<>(engines); // keeps the order of the report stable
        this.progress = progress;
    }

    void warmUp(int runs) {
        progress.accept("Warming up...");
        List<OrderEvent> events = EventStreamGenerator.generate(WARM_UP_SIZE, SEED);
        for (int run = 0; run < runs; run++) {
            for (Supplier<MatchingEngine> engine : engines.values()) {
                EngineRun.measure(events, engine); // result ignored on purpose
            }
        }
    }

    /**
     * Measures one size.
     *
     * @throws IllegalStateException if any run of any engine gives a different output
     */
    List<BenchmarkResult> run(BenchmarkSize size, int runs) {
        // Generated once, outside all timing, and shared by every run of both engines.
        List<OrderEvent> events = EventStreamGenerator.generate(size, SEED);
        Map<String, List<EngineRun>> measured = new LinkedHashMap<>();
        engines.keySet().forEach(name -> measured.put(name, new ArrayList<>()));

        EngineOutput reference = null;
        for (int run = 1; run <= runs; run++) {
            // Taking turns spreads any temporary slowdown of the computer over both engines.
            for (Map.Entry<String, Supplier<MatchingEngine>> engine : engines.entrySet()) {
                String description = String.format("%,d events, %s, run %d of %d",
                        size.events(), engine.getKey(), run, runs);
                EngineRun result = EngineRun.measure(events, engine.getValue());
                if (reference == null) {
                    reference = result.output();
                } else {
                    result.output().requireSameAs(reference, description);
                }
                // Keep the numbers but share one output, or memory would fill with copies.
                measured.get(engine.getKey()).add(new EngineRun(result.totalNanos(),
                        result.insertNanos(), result.matchNanos(), result.cancelNanos(),
                        result.memoryBytes(), reference));
                progress.accept(String.format("%s: %,.1f ms", description,
                        result.totalNanos() / 1e6));
            }
        }

        // Every output was equal to the reference, so these counts are true for all runs.
        StreamStatistics statistics = StreamStatistics.from(events, reference);
        List<BenchmarkResult> results = new ArrayList<>();
        measured.forEach((name, engineRuns) -> results.add(
                BenchmarkResult.average(size, name, events, engineRuns, statistics)));
        return results;
    }
}
