package com.matchbook.model;

import java.util.List;

/**
 * The whole order book at one moment, in priority order (next to trade comes first).
 *
 * <p>Why a record of lists: records and lists compare by value. We can therefore check that
 * two engines ended with the same book using a single equals().
 *
 * @param bids buy orders: highest price first, then earliest arrival
 * @param asks sell orders: lowest price first, then earliest arrival
 */
public record OrderBookSnapshot(List<RestingOrder> bids, List<RestingOrder> asks) {

    // List.copyOf makes unmodifiable copies. Without it, a later change to the list that was
    // passed in would also change this "snapshot".
    public OrderBookSnapshot {
        bids = List.copyOf(bids);
        asks = List.copyOf(asks);
    }
}
