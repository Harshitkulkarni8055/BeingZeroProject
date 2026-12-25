package com.matchbook.benchmark;

import com.matchbook.engine.MatchingEngine;
import com.matchbook.model.Order;
import java.util.List;
import java.util.function.Supplier;

/**
 * The measurements from playing one stream through one new engine, once.
 *
 * @param totalNanos    time for the whole stream
 * @param insertNanos   part of the total spent on RESTING and ADDITIONAL events
 * @param matchNanos    part of the total spent on MARKETABLE events
 * @param cancelNanos   part of the total spent on CANCEL events
 * @param memoryBytes   memory the engine holds at the end of the stream
 * @param output        what the engine produced, used to check that it is correct
 */
record EngineRun(long totalNanos, long insertNanos, long matchNanos, long cancelNanos,
        long memoryBytes, EngineOutput output) {

    static EngineRun measure(List<OrderEvent> events, Supplier<MatchingEngine> newEngine) {
        // Prepare everything before starting the clock, so that we time only the engine.
        int count = events.size();
        Order[] orders = new Order[count]; // null means the event is a cancellation
        long[] cancelIds = new long[count];
        int[] kinds = new int[count];
        int[] outcomes = new int[count];
        for (int i = 0; i < count; i++) {
            OrderEvent event = events.get(i);
            if (event.type() == EventType.CANCEL) {
                cancelIds[i] = event.orderId();
            } else {
                orders[i] = event.newOrder();
            }
            kinds[i] = switch (event.type()) {
                case RESTING, ADDITIONAL -> 0;
                case MARKETABLE -> 1;
                case CANCEL -> 2;
            };
        }
        long[] nanosByKind = new long[3];

        long memoryBefore = usedMemoryAfterCleanup();
        MatchingEngine engine = newEngine.get();

        // We read the clock once per event: the end of one event is the start of the next.
        // The three parts therefore always add up exactly to the total. Reading the clock
        // costs a little time too, and that cost is the same for both engines.
        long start = System.nanoTime();
        long previous = start;
        for (int i = 0; i < count; i++) {
            Order order = orders[i];
            // Storing the result also stops Java from skipping work whose result is unused.
            outcomes[i] = order != null
                    ? engine.submit(order).size()
                    : engine.cancel(cancelIds[i]) ? 1 : 0;
            long now = System.nanoTime();
            nanosByKind[kinds[i]] += now - previous;
            previous = now;
        }
        long total = previous - start;

        // The engine keeps its trade log and used IDs, and the book stays full to the end of
        // the stream. So the end is also about when the engine holds the most memory.
        long memory = Math.max(0, usedMemoryAfterCleanup() - memoryBefore);

        EngineOutput output = new EngineOutput(outcomes, engine.trades(), engine.orderBook());
        return new EngineRun(total, nanosByKind[0], nanosByKind[1], nanosByKind[2],
                memory, output);
    }

    /**
     * Memory in use after removing garbage. Without the cleanup, the number would mostly
     * show when Java last happened to collect garbage, not what the engine needs.
     */
    private static long usedMemoryAfterCleanup() {
        System.gc();
        Runtime runtime = Runtime.getRuntime();
        return runtime.totalMemory() - runtime.freeMemory();
    }
}
