package com.matchbook.benchmark;

import com.matchbook.engine.MatchingEngine;
import com.matchbook.engine.naive.NaiveMatchingEngine;
import com.matchbook.engine.optimized.OptimizedMatchingEngine;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Starts the benchmark.
 *
 * <p>Options, all optional:
 * <pre>
 *   --events=10000,50000   run only these sizes (default: all five)
 *   --runs=5               measured runs per engine and size
 *   --out=FILE             where to write the CSV file
 * </pre>
 */
public final class BenchmarkMain {

    private static final int WARM_UP_RUNS = 10;

    private BenchmarkMain() {
    }

    public static void main(String[] args) throws IOException {
        List<BenchmarkSize> sizes = BenchmarkSize.ALL;
        int runs = 5;
        Path csv = Path.of("benchmark-results", "benchmark.csv");
        for (String arg : args) {
            String value = arg.substring(arg.indexOf('=') + 1);
            if (arg.startsWith("--events=")) {
                List<Integer> wanted = Arrays.stream(value.split(",")).map(Integer::valueOf).toList();
                sizes = BenchmarkSize.ALL.stream().filter(s -> wanted.contains(s.events())).toList();
                if (sizes.size() != wanted.size()) {
                    throw new IllegalArgumentException("Unknown or repeated size in " + arg);
                }
            } else if (arg.startsWith("--runs=")) {
                runs = Integer.parseInt(value);
                if (runs < 1) {
                    throw new IllegalArgumentException("Need at least one run: " + arg);
                }
            } else if (arg.startsWith("--out=")) {
                csv = Path.of(value);
            } else {
                throw new IllegalArgumentException("Unknown option: " + arg);
            }
        }

        Map<String, Supplier<MatchingEngine>> engines = new LinkedHashMap<>();
        engines.put("naive", NaiveMatchingEngine::new);
        engines.put("optimized", OptimizedMatchingEngine::new);
        BenchmarkRunner runner = new BenchmarkRunner(engines, System.out::println);

        Files.createDirectories(csv.toAbsolutePath().getParent());
        runner.warmUp(WARM_UP_RUNS);
        List<BenchmarkResult> results = new ArrayList<>();
        for (BenchmarkSize size : sizes) {
            results.addAll(runner.run(size, runs));
            // Save after every size, so that stopping a long benchmark keeps finished sizes.
            Files.write(csv, BenchmarkReport.csvLines(results));
        }
        System.out.println(BenchmarkReport.console(results));
        System.out.println("Every run of both engines gave the same trades and final book.");
        System.out.println("CSV written to " + csv);
    }
}
