package com.matchbook.model;

/**
 * Where an order is in its life.
 *
 * <p>The only allowed changes are ACTIVE to FILLED and ACTIVE to CANCELLED.
 * FILLED and CANCELLED are final: an order never becomes active again.
 */
public enum OrderStatus {
    /**
     * Still has quantity left to trade. A partially filled order is also ACTIVE, because
     * it can still match. To detect a partial fill, compare the remaining quantity with
     * the original quantity.
     */
    ACTIVE,

    /** Its whole quantity has traded. */
    FILLED,

    /** Withdrawn before it was completely filled. Trades already made still stand. */
    CANCELLED
}
