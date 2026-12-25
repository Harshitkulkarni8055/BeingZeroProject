package com.matchbook.benchmark;

/** The four kinds of event in a benchmark stream, with their required share of it. */
public enum EventType {
    /** A limit order placed on its own side of the market, so it cannot trade yet. */
    RESTING(40),

    /** An order priced to trade immediately with orders already in the book. */
    MARKETABLE(30),

    /** Cancels an order that is in the book at that moment. */
    CANCEL(15),

    /** Another resting order that joins an existing price level, creating a longer queue. */
    ADDITIONAL(15);

    /** Percentage of all events. */
    public final int percent;

    EventType(int percent) {
        this.percent = percent;
    }
}
