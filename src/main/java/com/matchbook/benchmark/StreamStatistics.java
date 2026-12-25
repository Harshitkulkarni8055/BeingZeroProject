package com.matchbook.benchmark;

import com.matchbook.model.OrderSide;
import com.matchbook.model.Trade;
import java.util.List;

/**
 * Counts describing what happened during a run.
 *
 * <p>They are worked out afterwards from the engine's output, because counting inside the
 * timed loop would make the engine look slower than it is.
 *
 * @param trades           number of executed trades
 * @param partialFills     trades that left the RESTING order with quantity still to trade
 * @param cancellations    number of successful cancellations
 * @param maxActiveOrders  largest number of orders resting in the book after any event
 */
record StreamStatistics(int trades, int partialFills, int cancellations, int maxActiveOrders) {

    static StreamStatistics from(List<OrderEvent> events, EngineOutput output) {
        // IDs count up from 1 and there is at most one per event, so an array is enough.
        int[] remaining = new int[events.size() + 1];
        int nextTrade = 0;
        int partialFills = 0;
        int cancellations = 0;
        int active = 0;
        int maxActive = 0;

        for (int i = 0; i < events.size(); i++) {
            OrderEvent event = events.get(i);
            int outcome = output.outcomes()[i];
            int id = (int) event.orderId();
            if (event.type() == EventType.CANCEL) {
                cancellations += outcome;
                active -= outcome;
                continue;
            }
            remaining[id] = event.quantity();
            // The outcome says how many of the next trades in the log belong to this order.
            for (int t = 0; t < outcome; t++) {
                Trade trade = output.trades().get(nextTrade++);
                int restingId = (int) (event.side() == OrderSide.BUY
                        ? trade.sellOrderId() : trade.buyOrderId());
                remaining[id] -= trade.quantity();
                remaining[restingId] -= trade.quantity();
                if (remaining[restingId] == 0) {
                    active--;
                } else {
                    partialFills++;
                }
            }
            if (remaining[id] > 0) {
                active++;
            }
            maxActive = Math.max(maxActive, active);
        }
        return new StreamStatistics(nextTrade, partialFills, cancellations, maxActive);
    }
}
