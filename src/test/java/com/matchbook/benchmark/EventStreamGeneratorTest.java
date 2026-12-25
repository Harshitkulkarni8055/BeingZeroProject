package com.matchbook.benchmark;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.matchbook.engine.naive.NaiveMatchingEngine;
import com.matchbook.engine.optimized.OptimizedMatchingEngine;
import java.util.List;
import java.util.function.Predicate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Checks that the stream is really what the brief asks for. The naive engine plays it here,
 * because the generator itself uses the optimized one.
 */
class EventStreamGeneratorTest {

    private static final BenchmarkSize SMALL = BenchmarkSize.ALL.get(0);

    @Test
    void sameSeedGivesTheSameStream() {
        assertEquals(EventStreamGenerator.generate(SMALL, 7), EventStreamGenerator.generate(SMALL, 7));
        assertNotEquals(EventStreamGenerator.generate(SMALL, 7),
                EventStreamGenerator.generate(SMALL, 8));
    }

    @Test
    void mixIsExactly40And30And15And15Percent() {
        List<OrderEvent> events = EventStreamGenerator.generate(SMALL, 42);
        assertEquals(10_000, events.size());
        assertEquals(4_000, count(events, e -> e.type() == EventType.RESTING));
        assertEquals(3_000, count(events, e -> e.type() == EventType.MARKETABLE));
        assertEquals(1_500, count(events, e -> e.type() == EventType.CANCEL));
        assertEquals(1_500, count(events, e -> e.type() == EventType.ADDITIONAL));
    }

    @ParameterizedTest
    @ValueSource(longs = {1, 2, 42})
    void everyEventDoesWhatItsTypePromises(long seed) {
        List<OrderEvent> events = EventStreamGenerator.generate(SMALL, seed);
        int[] outcomes = EngineRun.measure(events, NaiveMatchingEngine::new).output().outcomes();
        for (int i = 0; i < events.size(); i++) {
            OrderEvent event = events.get(i);
            switch (event.type()) {
                case RESTING, ADDITIONAL -> assertEquals(0, outcomes[i], "traded: " + event);
                case MARKETABLE -> assertTrue(outcomes[i] > 0, "did not trade: " + event);
                case CANCEL -> assertEquals(1, outcomes[i], "cancelled nothing: " + event);
            }
        }
    }

    @Test
    void streamContainsTheRequiredSituations() {
        List<OrderEvent> events = EventStreamGenerator.generate(SMALL, 42);
        EngineOutput output = EngineRun.measure(events, NaiveMatchingEngine::new).output();

        long levels = output.finalBook().bids().stream().map(order -> order.price()).distinct().count();
        assertTrue(levels >= 20, "distinct buy prices: " + levels);
        assertTrue(output.finalBook().bids().size() > 2 * levels, "too few orders share a price");

        long sweeps = 0;
        for (int outcome : output.outcomes()) {
            sweeps += outcome > 1 ? 1 : 0;
        }
        assertTrue(sweeps > 300, "orders that traded more than once: " + sweeps);
        assertTrue(StreamStatistics.from(events, output).partialFills() > 1_000);
    }

    // The largest number of resting orders must be within 5% of the size the brief gives.
    // This uses the optimized engine, because the naive one needs minutes for the largest
    // sizes. The benchmark itself still compares both engines at every size.
    @ParameterizedTest
    @ValueSource(ints = {0, 1, 2, 3, 4})
    void bookGrowsToTheRequestedScale(int index) {
        BenchmarkSize size = BenchmarkSize.ALL.get(index);
        List<OrderEvent> events = EventStreamGenerator.generate(size, 42);
        EngineOutput output = EngineRun.measure(events, OptimizedMatchingEngine::new).output();
        int max = StreamStatistics.from(events, output).maxActiveOrders();
        assertEquals(size.activeScale(), max, size.activeScale() * 0.05);
    }

    private static long count(List<OrderEvent> events, Predicate<OrderEvent> condition) {
        return events.stream().filter(condition).count();
    }
}
