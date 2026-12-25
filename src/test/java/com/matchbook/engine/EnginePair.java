package com.matchbook.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.matchbook.engine.naive.NaiveMatchingEngine;
import com.matchbook.engine.optimized.OptimizedMatchingEngine;
import com.matchbook.model.Order;
import com.matchbook.model.OrderBookSnapshot;
import com.matchbook.model.OrderSide;
import com.matchbook.model.OrderStatus;
import com.matchbook.model.RestingOrder;
import com.matchbook.model.Trade;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * Test helper that sends every event to both engines and fails at the first difference.
 *
 * <p>Checking after each event, rather than only at the end, points straight at the event
 * that caused a mismatch.
 */
final class EnginePair {

    private final MatchingEngine naive = new NaiveMatchingEngine();
    private final MatchingEngine optimized = new OptimizedMatchingEngine();

    // Orders change as they fill, so each engine needs its own copy of every order. We keep
    // both copies to compare their final state. The order with ID n is at position n - 1.
    private final List<Order> naiveOrders = new ArrayList<>();
    private final List<Order> optimizedOrders = new ArrayList<>();

    // Everything sent so far, so that a failure message shows how to repeat it.
    private final List<String> history = new ArrayList<>();

    /** Submits the same order to both engines. IDs and timestamps are 1, 2, 3... */
    List<Trade> submit(OrderSide side, int price, int quantity) {
        long id = naiveOrders.size() + 1;
        history.add(side + " id=" + id + " price=" + price + " qty=" + quantity);
        Order forNaive = new Order(id, side, price, quantity, id);
        Order forOptimized = new Order(id, side, price, quantity, id);
        naiveOrders.add(forNaive);
        optimizedOrders.add(forOptimized);

        List<Trade> expected = naive.submit(forNaive);
        List<Trade> actual = optimized.submit(forOptimized);
        // Trade is a record, so this compares buyer, seller, price, quantity and sequence.
        assertEquals(expected, actual, () -> failure("trades from this order"));
        checkBestPrices();
        return actual;
    }

    /** Cancels the same ID in both engines. */
    boolean cancel(long id) {
        history.add("CANCEL id=" + id);
        boolean expected = naive.cancel(id);
        boolean actual = optimized.cancel(id);
        assertEquals(expected, actual, () -> failure("cancellation result"));
        checkBestPrices();
        return actual;
    }

    private void checkBestPrices() {
        assertEquals(naive.bestBid(), optimized.bestBid(), () -> failure("best bid"));
        assertEquals(naive.bestAsk(), optimized.bestAsk(), () -> failure("best ask"));
    }

    /** Compares all observable state. This copies whole books, so it is the slower check. */
    void checkEverything() {
        OrderBookSnapshot expected = naive.orderBook();
        OrderBookSnapshot actual = optimized.orderBook();
        // Each entry holds ID, price, remaining quantity and timestamp, in priority order.
        assertEquals(expected.bids(), actual.bids(), () -> failure("buy book"));
        assertEquals(expected.asks(), actual.asks(), () -> failure("sell book"));
        assertEquals(naive.trades(), optimized.trades(), () -> failure("full trade log"));

        // Check finished orders too: they have left the book, so the book cannot show them.
        Set<Long> activeIds = new TreeSet<>();
        for (int i = 0; i < naiveOrders.size(); i++) {
            Order a = naiveOrders.get(i);
            Order b = optimizedOrders.get(i);
            assertEquals(a.getStatus(), b.getStatus(), () -> failure("status of " + b));
            assertEquals(a.getRemainingQuantity(), b.getRemainingQuantity(),
                    () -> failure("remaining quantity of " + b));
            if (b.getStatus() == OrderStatus.ACTIVE) {
                activeIds.add(b.getId());
            }
        }

        // The active orders must be exactly the orders in the book: none lost, none left over.
        Set<Long> idsInBook = new TreeSet<>();
        actual.bids().forEach(order -> idsInBook.add(order.orderId()));
        actual.asks().forEach(order -> idsInBook.add(order.orderId()));
        assertEquals(activeIds, idsInBook, () -> failure("active orders"));
    }

    /** One side of the book. Safe to read from one engine once checkEverything() passes. */
    List<RestingOrder> restingOn(OrderSide side) {
        OrderBookSnapshot book = optimized.orderBook();
        return side == OrderSide.BUY ? book.bids() : book.asks();
    }

    int ordersSubmitted() {
        return naiveOrders.size();
    }

    // Shows only the latest events, because a random stream can be thousands long.
    private String failure(String what) {
        int from = Math.max(0, history.size() - 10);
        return "Engines disagree on " + what + " after event " + history.size()
                + ". Latest events: " + history.subList(from, history.size());
    }
}
