package com.matchbook.model;

/**
 * One executed transaction between a buy order and a sell order.
 *
 * <p>Why a record: a trade is a historical fact, so it must never change. A record makes
 * its fields final and generates equals(), which compares by value. That lets us check that
 * both engines produced the same trades by simply comparing their two lists.
 *
 * @param buyOrderId  ID of the buying order
 * @param sellOrderId ID of the selling order
 * @param price       price in whole ticks; the engine must pass the RESTING order's price
 * @param quantity    number of units traded
 */
public record Trade(long buyOrderId, long sellOrderId, int price, int quantity) {

    // A "compact constructor": it runs these checks, then Java assigns the fields for us.
    public Trade {
        if (price <= 0) {
            throw new IllegalArgumentException("Price must be positive, but was " + price);
        }
        if (quantity <= 0) {
            throw new IllegalArgumentException("Quantity must be positive, but was " + quantity);
        }
    }
}
