package com.matchbook.benchmark;

import com.matchbook.model.Order;
import com.matchbook.model.OrderSide;

/**
 * One instruction for an engine. It never changes, so one stream can safely be replayed
 * through any number of engines.
 *
 * @param type     what kind of event this is
 * @param orderId  the new order's ID, or the ID to cancel
 * @param side     side of the new order; null for a cancellation
 * @param price    limit price in ticks; 0 for a cancellation
 * @param quantity number of units; 0 for a cancellation
 */
public record OrderEvent(EventType type, long orderId, OrderSide side, int price, int quantity) {

    /**
     * Builds a new Order for this event. Orders change as they fill, so every run of every
     * engine needs its own. IDs count up from 1, so the ID also works as the timestamp.
     */
    Order newOrder() {
        return new Order(orderId, side, price, quantity, orderId);
    }
}
