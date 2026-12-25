package com.matchbook.engine;

import com.matchbook.model.Order;
import com.matchbook.model.OrderBookSnapshot;
import com.matchbook.model.Trade;
import java.util.List;
import java.util.OptionalInt;

/**
 * What every matching engine must do. HOW it does it is up to each implementation.
 *
 * <p>Given the same calls, all implementations must return the same results. Only speed and
 * memory use may differ. MatchingEngineContractTest checks these rules for each engine.
 *
 * <p><b>Priority rules</b>
 * <ol>
 *   <li>Price: the highest buy and the lowest sell trade first.
 *   <li>Time: at the same price, the earliest arrival trades first.
 * </ol>
 *
 * <p>Engines are not thread-safe. Orders are handled one at a time, because the result
 * depends on the exact order in which they arrive.
 */
public interface MatchingEngine {

    /**
     * Matches an incoming order, then rests any unfilled quantity in the book.
     *
     * <p>A buy and a sell are compatible when the buy price is greater than or equal to the
     * sell price. Matching continues until the incoming order is filled or no compatible
     * order remains. Each trade uses the RESTING order's price.
     *
     * <p>The engine updates the given order as it fills. Do not change the order after
     * submitting it, and never give the same object to two engines.
     *
     * <p>Timestamps must strictly increase from one accepted order to the next. Otherwise
     * "earliest timestamp" and "first into the queue" could pick different orders, and two
     * correct-looking engines would disagree.
     *
     * <p>A rejected order leaves the engine completely unchanged.
     *
     * @param order a new order: ACTIVE, with nothing filled yet
     * @return the trades caused by this order, in execution order; empty if there were none.
     *         The list cannot be modified.
     * @throws NullPointerException if order is null
     * @throws IllegalArgumentException if the order is not new, if its ID was ever accepted
     *         before (even if that order is now filled or cancelled), or if its timestamp is not
     *         later than that of the last accepted order
     */
    List<Trade> submit(Order order);

    /**
     * Cancels a resting order, removing its remaining quantity from the book.
     *
     * <p>Failing to find the order is a normal result, not an error: in a real market an
     * order can fill just before its cancellation arrives. Earlier trades still stand.
     *
     * @param orderId ID of the order to cancel
     * @return true if it was cancelled; false if it is unknown, filled or already cancelled
     */
    boolean cancel(long orderId);

    /**
     * Returns the highest resting buy price.
     *
     * <p>OptionalInt makes the caller deal with an empty side. A stand-in such as 0 or -1
     * could be mistaken for a real price.
     *
     * @return the best bid in ticks, or empty if there are no buy orders
     */
    OptionalInt bestBid();

    /**
     * Returns the lowest resting sell price.
     *
     * @return the best ask in ticks, or empty if there are no sell orders
     */
    OptionalInt bestAsk();

    /**
     * Returns a copy of the current book. Later engine activity does not change it.
     *
     * <p>This copies every resting order, so it is meant for display and checking, not for
     * use inside matching.
     */
    OrderBookSnapshot orderBook();

    /**
     * Returns a copy of every trade so far, oldest first. Later activity does not change it.
     *
     * <p>This is the full history, while {@link #submit} returns only the trades that one
     * order caused. The list cannot be modified.
     */
    List<Trade> trades();
}
