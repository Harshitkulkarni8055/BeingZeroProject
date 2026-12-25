package com.matchbook.engine.optimized;

import com.matchbook.engine.MatchingEngine;
import com.matchbook.model.Order;
import com.matchbook.model.OrderBookSnapshot;
import com.matchbook.model.OrderSide;
import com.matchbook.model.OrderStatus;
import com.matchbook.model.RestingOrder;
import com.matchbook.model.Trade;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;
import java.util.TreeMap;

/**
 * The fast engine. It keeps the book organised at all times, so it never has to search it.
 *
 * <p>Three structures work together:
 * <ul>
 *   <li><b>TreeMap</b> (price to level): a red-black tree, which is a self-balancing search
 *       tree. It keeps prices sorted, so the best price is always the first key.
 *   <li><b>LinkedHashMap</b> (one per price level): the FIFO queue. It remembers insertion
 *       order using a doubly linked list, so the first entry is the oldest order.
 *   <li><b>HashMap</b> (ID to order): finds an order to cancel without searching the book.
 * </ul>
 *
 * <p><b>Why not ArrayDeque for the queue?</b> It is excellent at both ends, but removing from
 * the middle means scanning it and shifting elements. LinkedHashMap removes any order by ID
 * in O(1) and keeps the rest in order, which is exactly what cancellation needs.
 *
 * <p>Costs, where P is the number of price levels on a side, F is the number of resting orders
 * filled and L is the number of levels emptied:
 * <ul>
 *   <li>add a resting order, or find the best price: O(log P)
 *   <li>cancel: O(1) to find the order, then O(log P) to reach its price level
 *   <li>match one incoming order: O(F + (L + 1) log P)
 * </ul>
 *
 * <p>Three facts are true between calls, and every method must keep them true:
 * <ol>
 *   <li>No price level is empty, so the first key is always a real best price.
 *   <li>An order is in restingById exactly when it is in a price level.
 *   <li>Every order in the book is ACTIVE.
 * </ol>
 */
public final class OptimizedMatchingEngine implements MatchingEngine {

    // Each side is sorted with its best price first. Buys need reverse order because the
    // highest buy is best. After this, "first" means "best" on both sides.
    private final TreeMap<Integer, LinkedHashMap<Long, Order>> bids =
            new TreeMap<>(Comparator.reverseOrder());
    private final TreeMap<Integer, LinkedHashMap<Long, Order>> asks = new TreeMap<>();

    // Only orders that are in the book right now. Filled and cancelled orders are removed.
    private final Map<Long, Order> restingById = new HashMap<>();

    // Every ID ever accepted. It is separate from restingById, because an ID stays used
    // even after its order has left the book.
    private final Set<Long> acceptedIds = new HashSet<>();

    private final List<Trade> tradeHistory = new ArrayList<>();

    // Smallest possible long, so any first timestamp is accepted.
    private long latestTimestamp = Long.MIN_VALUE;

    @Override
    public List<Trade> submit(Order incoming) {
        requireAcceptable(incoming);
        acceptedIds.add(incoming.getId());
        latestTimestamp = incoming.getTimestamp();

        List<Trade> executed = incoming.getSide() == OrderSide.BUY
                ? matchAgainst(asks, incoming)
                : matchAgainst(bids, incoming);

        if (incoming.getStatus() == OrderStatus.ACTIVE) {
            rest(incoming);
        }
        tradeHistory.addAll(executed);
        return List.copyOf(executed);
    }

    /**
     * Works through the opposite side one price level at a time, from the best price.
     *
     * <p>Every order in a level has the same price, so compatibility is checked once per
     * level, not once per order.
     */
    private List<Trade> matchAgainst(
            TreeMap<Integer, LinkedHashMap<Long, Order>> opposite, Order incoming) {
        List<Trade> executed = new ArrayList<>();
        while (incoming.getStatus() == OrderStatus.ACTIVE && !opposite.isEmpty()) {
            Map.Entry<Integer, LinkedHashMap<Long, Order>> best = opposite.firstEntry();
            if (!accepts(incoming, best.getKey())) {
                break; // Levels are sorted, so every later price is even worse.
            }
            LinkedHashMap<Long, Order> level = best.getValue();
            consumeLevel(level, incoming, executed);

            // Fact 1: never leave an empty level behind, or it would look like a best price.
            // If the level still has orders, the incoming order is filled and the loop ends.
            if (level.isEmpty()) {
                opposite.pollFirstEntry();
            }
        }
        return executed;
    }

    /** Trades with one level's orders, oldest first, until the level or incoming runs out. */
    private void consumeLevel(
            LinkedHashMap<Long, Order> level, Order incoming, List<Trade> executed) {
        // An iterator is needed because we remove orders while walking through them. Removing
        // directly from the map inside a for-each loop would throw an exception.
        Iterator<Order> oldestFirst = level.values().iterator();
        while (incoming.getStatus() == OrderStatus.ACTIVE && oldestFirst.hasNext()) {
            Order resting = oldestFirst.next();
            int traded = Math.min(incoming.getRemainingQuantity(), resting.getRemainingQuantity());
            incoming.fill(traded);
            resting.fill(traded);
            executed.add(tradeBetween(incoming, resting, traded));

            // Fact 2: a filled order must leave the level and the ID map together.
            // A partly filled one is not touched, so it stays at the front of the queue.
            if (resting.getStatus() == OrderStatus.FILLED) {
                oldestFirst.remove();
                restingById.remove(resting.getId());
            }
        }
    }

    /** Would this order trade at the given resting price? */
    private static boolean accepts(Order incoming, int restingPrice) {
        return switch (incoming.getSide()) {
            case BUY -> restingPrice <= incoming.getPrice(); // never pay above the limit
            case SELL -> restingPrice >= incoming.getPrice(); // never sell below the limit
        };
    }

    /** Builds the trade record, using the resting order's price as the rules require. */
    private static Trade tradeBetween(Order incoming, Order resting, int quantity) {
        return switch (incoming.getSide()) {
            case BUY -> new Trade(incoming.getId(), resting.getId(), resting.getPrice(), quantity);
            case SELL -> new Trade(resting.getId(), incoming.getId(), resting.getPrice(), quantity);
        };
    }

    /** Puts an order at the back of the queue for its price, creating the level if needed. */
    private void rest(Order order) {
        levelsFor(order.getSide())
                .computeIfAbsent(order.getPrice(), price -> new LinkedHashMap<>())
                .put(order.getId(), order);
        restingById.put(order.getId(), order);
    }

    @Override
    public boolean cancel(long orderId) {
        // remove() both finds the order and takes it out of the ID map in one step.
        Order order = restingById.remove(orderId);
        if (order == null) {
            return false; // Unknown, filled or already cancelled.
        }
        // The order tells us its side and price, which lead straight to its level.
        TreeMap<Integer, LinkedHashMap<Long, Order>> levels = levelsFor(order.getSide());
        LinkedHashMap<Long, Order> level = levels.get(order.getPrice());
        level.remove(orderId); // O(1), even from the middle of the queue.
        if (level.isEmpty()) {
            levels.remove(order.getPrice());
        }
        order.cancel();
        return true;
    }

    @Override
    public OptionalInt bestBid() {
        return firstPrice(bids);
    }

    @Override
    public OptionalInt bestAsk() {
        return firstPrice(asks);
    }

    /** The first key is the best price, found by walking down one edge of the tree. */
    private static OptionalInt firstPrice(TreeMap<Integer, LinkedHashMap<Long, Order>> levels) {
        // firstKey() throws an exception on an empty map, so check first.
        return levels.isEmpty() ? OptionalInt.empty() : OptionalInt.of(levels.firstKey());
    }

    @Override
    public OrderBookSnapshot orderBook() {
        return new OrderBookSnapshot(copyOf(bids), copyOf(asks));
    }

    /** No sorting needed: levels are already in price order, and queues in time order. */
    private static List<RestingOrder> copyOf(TreeMap<Integer, LinkedHashMap<Long, Order>> levels) {
        List<RestingOrder> copy = new ArrayList<>();
        for (LinkedHashMap<Long, Order> level : levels.values()) {
            for (Order order : level.values()) {
                copy.add(new RestingOrder(order.getId(), order.getPrice(),
                        order.getRemainingQuantity(), order.getTimestamp()));
            }
        }
        return copy;
    }

    @Override
    public List<Trade> trades() {
        return List.copyOf(tradeHistory);
    }

    private TreeMap<Integer, LinkedHashMap<Long, Order>> levelsFor(OrderSide side) {
        return side == OrderSide.BUY ? bids : asks;
    }

    /** Enforces the contract's rules for new orders, before anything is changed. */
    private void requireAcceptable(Order order) {
        boolean untouched = order.getStatus() == OrderStatus.ACTIVE
                && order.getRemainingQuantity() == order.getOriginalQuantity();
        if (!untouched) {
            throw new IllegalArgumentException("Only new orders can be submitted: " + order);
        }
        if (acceptedIds.contains(order.getId())) {
            throw new IllegalArgumentException("Duplicate order ID: " + order);
        }
        // This also protects FIFO: "added later" and "arrived later" always mean the same.
        if (order.getTimestamp() <= latestTimestamp) {
            throw new IllegalArgumentException("Timestamp is not after " + latestTimestamp
                    + ": " + order);
        }
    }
}
