package com.matchbook.model;

/**
 * A read-only picture of one order waiting in the book.
 *
 * <p>Why not return the Order itself: Order can change. Handing out the engine's own
 * object would let a caller fill or cancel it behind the engine's back. This record is a
 * copy, so it is safe to share.
 *
 * <p>There is no side field, because {@link OrderBookSnapshot} already keeps the
 * buy orders and sell orders in separate lists.
 *
 * @param orderId           ID of the resting order
 * @param price             limit price in whole ticks
 * @param remainingQuantity units still waiting to trade
 * @param timestamp         arrival sequence, where smaller means earlier
 */
public record RestingOrder(long orderId, int price, int remainingQuantity, long timestamp) {
}
