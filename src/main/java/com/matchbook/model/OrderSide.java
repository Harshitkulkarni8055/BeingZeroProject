package com.matchbook.model;

/**
 * Which side of the market an order is on.
 *
 * <p>Why an enum and not a String: the compiler rejects anything other than these two
 * values, so a typo such as "BUUY" can never reach the matching engine.
 */
public enum OrderSide {
    /** Wants to buy. The highest price has priority. */
    BUY,

    /** Wants to sell. The lowest price has priority. */
    SELL
}
