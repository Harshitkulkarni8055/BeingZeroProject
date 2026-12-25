package com.matchbook.benchmark;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Turns results into text. Locale.ROOT is used throughout, because some regions write
 * decimals with a comma, which would break the columns of a CSV file.
 */
final class BenchmarkReport {

    static final String CSV_HEADER = "events,active_scale,engine,runs,avg_total_ms,min_total_ms,"
            + "max_total_ms,avg_latency_ns,throughput_events_per_sec,avg_insertion_ns,"
            + "avg_matching_ns,avg_cancellation_ns,peak_memory_mb,trades,partial_fills,"
            + "cancellations,max_active_orders";

    private BenchmarkReport() {
    }

    static List<String> csvLines(List<BenchmarkResult> results) {
        List<String> lines = new ArrayList<>(List.of(CSV_HEADER));
        for (BenchmarkResult r : results) {
            lines.add(String.format(Locale.ROOT,
                    "%d,%d,%s,%d,%.3f,%.3f,%.3f,%.1f,%.0f,%.1f,%.1f,%.1f,%.2f,%d,%d,%d,%d",
                    r.size().events(), r.size().activeScale(), r.engine(), r.runs(),
                    r.totalMillis(), r.fastestMillis(), r.slowestMillis(), r.latencyNanos(),
                    r.eventsPerSecond(), r.insertNanos(), r.matchNanos(), r.cancelNanos(),
                    r.memoryMegabytes(), r.statistics().trades(), r.statistics().partialFills(),
                    r.statistics().cancellations(), r.statistics().maxActiveOrders()));
        }
        return lines;
    }

    static String console(List<BenchmarkResult> results) {
        StringBuilder text = new StringBuilder();
        text.append(String.format(Locale.ROOT, "%n%-10s %-10s %12s %12s %14s %11s %11s %11s %9s%n",
                "Events", "Engine", "Total ms", "ns/event", "Events/sec",
                "Insert ns", "Match ns", "Cancel ns", "Peak MB"));
        for (BenchmarkResult r : results) {
            text.append(String.format(Locale.ROOT,
                    "%-,10d %-10s %,12.1f %,12.0f %,14.0f %,11.0f %,11.0f %,11.0f %,9.1f%n",
                    r.size().events(), r.engine(), r.totalMillis(), r.latencyNanos(),
                    r.eventsPerSecond(), r.insertNanos(), r.matchNanos(), r.cancelNanos(),
                    r.memoryMegabytes()));
        }

        text.append(String.format(Locale.ROOT, "%n%-10s %12s %13s %14s %12s %12s%n", "Events",
                "Trades", "Partial fills", "Cancellations", "Max active", "Speedup"));
        // The counts are the same for every engine, so show them once for each size.
        for (BenchmarkSize size : results.stream().map(BenchmarkResult::size).distinct().toList()) {
            List<BenchmarkResult> sameSize =
                    results.stream().filter(r -> r.size().equals(size)).toList();
            BenchmarkResult first = sameSize.get(0);
            BenchmarkResult last = sameSize.get(sameSize.size() - 1);
            StreamStatistics s = first.statistics();
            text.append(String.format(Locale.ROOT, "%-,10d %,12d %,13d %,14d %,12d %,11.1fx%n",
                    size.events(), s.trades(), s.partialFills(), s.cancellations(),
                    s.maxActiveOrders(), first.totalMillis() / last.totalMillis()));
        }
        return text.toString();
    }
}
