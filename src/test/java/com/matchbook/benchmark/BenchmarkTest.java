package com.matchbook.benchmark;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.matchbook.engine.MatchingEngine;
import com.matchbook.engine.naive.NaiveMatchingEngine;
import com.matchbook.engine.optimized.OptimizedMatchingEngine;
import com.matchbook.model.Order;
import com.matchbook.model.OrderBookSnapshot;
import com.matchbook.model.OrderSide;
import com.matchbook.model.Trade;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

/** Checks the benchmark's counting, its safety check and its CSV output, but not speed. */
class BenchmarkTest {

    private static final BenchmarkSize TINY = new BenchmarkSize(2_000, 200);

    // Small enough to count by hand.
    @Test
    void statisticsMatchAHandCountedStream() {
        List<OrderEvent> events = List.of(
                new OrderEvent(EventType.RESTING, 1, OrderSide.SELL, 101, 10), // 1 active
                new OrderEvent(EventType.RESTING, 2, OrderSide.SELL, 102, 10), // 2 active
                new OrderEvent(EventType.RESTING, 3, OrderSide.BUY, 99, 10), // 3 active (the most)
                new OrderEvent(EventType.MARKETABLE, 4, OrderSide.BUY, 102, 4), // 1 has 6 left
                new OrderEvent(EventType.MARKETABLE, 5, OrderSide.BUY, 102, 9), // fills 1; 2 has 7
                new OrderEvent(EventType.CANCEL, 2, null, 0, 0), // succeeds
                new OrderEvent(EventType.CANCEL, 1, null, 0, 0)); // fails: already filled
        EngineOutput output = EngineRun.measure(events, NaiveMatchingEngine::new).output();
        // 3 trades; the first and the last of them left the resting order partly filled.
        assertEquals(new StreamStatistics(3, 2, 1, 3), StreamStatistics.from(events, output));
    }

    /**
     * Times differ on every computer, but these counts must not. If this test fails, the event
     * stream has changed, and new results cannot be compared with older ones.
     */
    @Test
    void benchmarkCountsAreReproducible() {
        List<OrderEvent> events =
                EventStreamGenerator.generate(BenchmarkSize.ALL.get(0), BenchmarkRunner.SEED);
        EngineOutput output = EngineRun.measure(events, NaiveMatchingEngine::new).output();
        assertEquals(new StreamStatistics(5_956, 2_956, 1_500, 1_008),
                StreamStatistics.from(events, output));
    }

    @Test
    void separateTimesAddUpToTheTotal() {
        EngineRun run = EngineRun.measure(EventStreamGenerator.generate(TINY, 1),
                OptimizedMatchingEngine::new);
        assertEquals(run.totalNanos(), run.insertNanos() + run.matchNanos() + run.cancelNanos());
        assertTrue(run.insertNanos() > 0 && run.matchNanos() > 0 && run.cancelNanos() > 0);
    }

    @Test
    void bothEnginesAreReportedWithTheSameCounts() {
        List<BenchmarkResult> results = runner(OptimizedMatchingEngine::new).run(TINY, 2);
        assertEquals(List.of("naive", "other"), results.stream().map(BenchmarkResult::engine).toList());
        assertEquals(results.get(0).statistics(), results.get(1).statistics());

        List<String> csv = BenchmarkReport.csvLines(results);
        assertEquals(3, csv.size()); // the header and two engines
        int columns = BenchmarkReport.CSV_HEADER.split(",").length;
        csv.forEach(line -> assertEquals(columns, line.split(",").length, line));
    }

    // The most important check: a wrong engine must never get a benchmark result.
    @Test
    void resultsAreRejectedWhenAnEngineIsWrong() {
        IllegalStateException wrongCancel = assertThrows(IllegalStateException.class,
                () -> runner(() -> new BrokenEngine(true, false)).run(TINY, 1));
        assertTrue(wrongCancel.getMessage().contains("event results"), wrongCancel.getMessage());

        IllegalStateException wrongLog = assertThrows(IllegalStateException.class,
                () -> runner(() -> new BrokenEngine(false, true)).run(TINY, 1));
        assertTrue(wrongLog.getMessage().contains("trade logs"), wrongLog.getMessage());
    }

    private static BenchmarkRunner runner(Supplier<MatchingEngine> other) {
        Map<String, Supplier<MatchingEngine>> engines = new LinkedHashMap<>();
        engines.put("naive", NaiveMatchingEngine::new);
        engines.put("other", other);
        return new BenchmarkRunner(engines, message -> { });
    }

    /** A correct engine with one fault added: it ignores cancellations or loses a trade. */
    private record BrokenEngine(MatchingEngine real, boolean ignoreCancels, boolean loseTrade)
            implements MatchingEngine {

        BrokenEngine(boolean ignoreCancels, boolean loseTrade) {
            this(new OptimizedMatchingEngine(), ignoreCancels, loseTrade);
        }

        @Override
        public List<Trade> submit(Order order) {
            return real.submit(order);
        }

        @Override
        public boolean cancel(long orderId) {
            return !ignoreCancels && real.cancel(orderId);
        }

        @Override
        public OptionalInt bestBid() {
            return real.bestBid();
        }

        @Override
        public OptionalInt bestAsk() {
            return real.bestAsk();
        }

        @Override
        public OrderBookSnapshot orderBook() {
            return real.orderBook();
        }

        @Override
        public List<Trade> trades() {
            List<Trade> trades = real.trades();
            return loseTrade ? trades.subList(1, trades.size()) : trades;
        }
    }
}
