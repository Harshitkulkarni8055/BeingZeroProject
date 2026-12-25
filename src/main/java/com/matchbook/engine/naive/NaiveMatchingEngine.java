package com.matchbook.engine.naive;

import com.matchbook.engine.MatchingEngine;
import com.matchbook.model.Order;
import com.matchbook.model.OrderBookSnapshot;
import com.matchbook.model.OrderSide;
import com.matchbook.model.OrderStatus;
import com.matchbook.model.RestingOrder;
import com.matchbook.model.Trade;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.OptionalInt;
import java.util.Set;

/**
 * The baseline engine: resting orders sit in plain lists, and every question about the
 * book is answered by scanning a list from start to end.
 *
 * <p>It is slow on purpose. Being simple makes it easy to check by hand, so it is our
 * reference for correct results and the baseline for measuring the optimized engine.
 *
 * <p>Costs, where N is the number of resting orders on the side being searched and F is the
 * number of resting orders an incoming order fills:
 * <ul>
 *   <li>add a resting order: O(1) on average
 *   <li>find the best order, or cancel: O(N)
 *   <li>match one incoming order: O(N x F), because each fill needs a new scan
 * </ul>
 */
public final class NaiveMatchingEngine implements MatchingEngine {

    // Separate lists, because an incoming order only ever matches the opposite side.
    // They are NOT sorted by price. New orders simply go at the end.
    private final List<Order> buyOrders = new ArrayList<>();
    private final List<Order> sellOrders = new ArrayList<>();

    private final List<Trade> trades = new ArrayList<>();

    // Every ID ever accepted. The lists alone are not enough, because filled and cancelled
    // orders leave them. This set is only for rejecting duplicates; it never helps matching
    // or cancelling, so those still have the naive cost we want to measure.
    private final Set<Long> usedIds = new HashSet<>();

    // Starts at the smallest long so that any first timestamp is accepted.
    private long lastTimestamp = Long.MIN_VALUE;

    @Override
    public List<Trade> submit(Order incoming) {
        // Check everything first: a rejected order must leave the engine unchanged.
        validate(incoming);
        usedIds.add(incoming.getId());
        lastTimestamp = incoming.getTimestamp();

        List<Order> oppositeOrders =
                incoming.getSide() == OrderSide.BUY ? sellOrders : buyOrders;
        List<Trade> newTrades = new ArrayList<>();

        while (incoming.getRemainingQuantity() > 0) {
            // Scan again on every pass, because the previous trade may have removed the best.
            int bestIndex = findBestIndex(oppositeOrders);
            if (bestIndex == -1) {
                break; // Nobody is left on the other side.
            }
            Order resting = oppositeOrders.get(bestIndex);
            if (!pricesCompatible(incoming, resting)) {
                break; // If even the best price is not good enough, no other price can be.
            }

            newTrades.add(executeTrade(incoming, resting));

            // A partly filled resting order stays where it is, so it keeps its priority.
            if (resting.getStatus() == OrderStatus.FILLED) {
                oppositeOrders.remove(bestIndex);
            }
        }

        // Whatever could not trade now waits in the book on the order's own side.
        if (incoming.getRemainingQuantity() > 0) {
            ordersOn(incoming.getSide()).add(incoming);
        }

        trades.addAll(newTrades);
        return List.copyOf(newTrades);
    }

    @Override
    public boolean cancel(long orderId) {
        // We only have an ID, so we do not know the side and may need to search both lists.
        // "||" stops early: the sell list is not searched if the order was a buy.
        return cancelIn(buyOrders, orderId) || cancelIn(sellOrders, orderId);
    }

    @Override
    public OptionalInt bestBid() {
        return bestPrice(buyOrders);
    }

    @Override
    public OptionalInt bestAsk() {
        return bestPrice(sellOrders);
    }

    @Override
    public OrderBookSnapshot orderBook() {
        return new OrderBookSnapshot(inPriorityOrder(buyOrders), inPriorityOrder(sellOrders));
    }

    @Override
    public List<Trade> trades() {
        return List.copyOf(trades);
    }

    /** Rejects any order the contract does not allow. A null order throws by itself here. */
    private void validate(Order order) {
        // Order's constructor already guarantees a positive price and quantity.
        if (order.getStatus() != OrderStatus.ACTIVE
                || order.getRemainingQuantity() != order.getOriginalQuantity()) {
            throw new IllegalArgumentException("Order must be new: " + order);
        }
        if (usedIds.contains(order.getId())) {
            throw new IllegalArgumentException("Order ID was already used: " + order);
        }
        if (order.getTimestamp() <= lastTimestamp) {
            throw new IllegalArgumentException(
                    "Timestamp must be later than " + lastTimestamp + ": " + order);
        }
    }

    private List<Order> ordersOn(OrderSide side) {
        return side == OrderSide.BUY ? buyOrders : sellOrders;
    }

    /**
     * Finds the order with the highest priority by looking at every order: O(N).
     *
     * <p>It returns the position, not the order, so the caller can remove the order
     * without searching for it a second time.
     *
     * @return the position of the best order, or -1 if the list is empty
     */
    private static int findBestIndex(List<Order> orders) {
        int bestIndex = -1;
        for (int i = 0; i < orders.size(); i++) {
            if (bestIndex == -1 || hasPriority(orders.get(i), orders.get(bestIndex))) {
                bestIndex = i;
            }
        }
        return bestIndex;
    }

    /** Price-time priority: should a trade before b? Both must be on the same side. */
    private static boolean hasPriority(Order a, Order b) {
        if (a.getPrice() != b.getPrice()) {
            // Buyers compete by offering more, and sellers compete by asking for less.
            return a.getSide() == OrderSide.BUY
                    ? a.getPrice() > b.getPrice()
                    : a.getPrice() < b.getPrice();
        }
        // Same price, so the earlier arrival wins (FIFO).
        return a.getTimestamp() < b.getTimestamp();
    }

    /** A trade is possible when the buyer will pay at least what the seller asks. */
    private static boolean pricesCompatible(Order incoming, Order resting) {
        return incoming.getSide() == OrderSide.BUY
                ? incoming.getPrice() >= resting.getPrice()
                : incoming.getPrice() <= resting.getPrice();
    }

    /** Fills both orders by the same amount and returns the resulting trade. */
    private static Trade executeTrade(Order incoming, Order resting) {
        // The smaller remaining quantity is the most that both sides can trade.
        int quantity = Math.min(incoming.getRemainingQuantity(), resting.getRemainingQuantity());
        incoming.fill(quantity);
        resting.fill(quantity);

        // Trade always lists the buyer first, whichever of the two arrived last.
        boolean incomingIsBuy = incoming.getSide() == OrderSide.BUY;
        long buyId = incomingIsBuy ? incoming.getId() : resting.getId();
        long sellId = incomingIsBuy ? resting.getId() : incoming.getId();

        // The resting order set its price first, so that is the price both get.
        return new Trade(buyId, sellId, resting.getPrice(), quantity);
    }

    /** Looks through one list for the ID: O(N). Returns false if it is not there. */
    private static boolean cancelIn(List<Order> orders, long orderId) {
        for (int i = 0; i < orders.size(); i++) {
            Order order = orders.get(i);
            if (order.getId() == orderId) {
                order.cancel();
                // Safe to remove inside the loop only because we return immediately.
                orders.remove(i);
                return true;
            }
        }
        return false;
    }

    private static OptionalInt bestPrice(List<Order> orders) {
        int bestIndex = findBestIndex(orders);
        return bestIndex == -1
                ? OptionalInt.empty()
                : OptionalInt.of(orders.get(bestIndex).getPrice());
    }

    /** Copies one side into read-only form, best order first. */
    private static List<RestingOrder> inPriorityOrder(List<Order> orders) {
        // Sort a copy, so that asking to see the book never changes the book itself.
        List<Order> sorted = new ArrayList<>(orders);
        // Two different orders never tie, because timestamps are unique.
        sorted.sort((a, b) -> a == b ? 0 : hasPriority(a, b) ? -1 : 1);

        List<RestingOrder> result = new ArrayList<>();
        for (Order order : sorted) {
            result.add(new RestingOrder(order.getId(), order.getPrice(),
                    order.getRemainingQuantity(), order.getTimestamp()));
        }
        return result;
    }
}
