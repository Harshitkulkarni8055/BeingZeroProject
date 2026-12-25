package com.matchbook.benchmark;

import com.matchbook.model.OrderBookSnapshot;
import com.matchbook.model.Trade;
import java.util.Arrays;
import java.util.List;

/**
 * Everything one engine produced from a stream. Two correct engines give equal outputs.
 *
 * @param outcomes  for each event, the number of trades; for a cancellation, 1 or 0
 * @param trades    the full trade log
 * @param finalBook the order book after the last event
 */
record EngineOutput(int[] outcomes, List<Trade> trades, OrderBookSnapshot finalBook) {

    /**
     * Fails if the outputs differ, so that times from a wrong engine are never reported.
     *
     * <p>We compare the fields ourselves because the equals() that Java generates for a record
     * would only check whether both hold the very same array, not equal contents.
     */
    void requireSameAs(EngineOutput other, String description) {
        String difference = !Arrays.equals(outcomes, other.outcomes) ? "event results"
                : !trades.equals(other.trades) ? "trade logs"
                : !finalBook.equals(other.finalBook) ? "final order books"
                : null;
        if (difference != null) {
            throw new IllegalStateException(
                    "Benchmark rejected: different " + difference + " in " + description);
        }
    }
}
