package com.matchbook.benchmark;

import com.matchbook.engine.MatchingEngine;
import com.matchbook.engine.optimized.OptimizedMatchingEngine;
import com.matchbook.model.Order;
import com.matchbook.model.OrderSide;
import com.matchbook.model.OrderStatus;
import com.matchbook.model.Trade;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Creates a repeatable stream of events: the same size and seed always give the same stream.
 *
 * <p>Random events alone would not do. A "resting" order might trade by accident, and a
 * cancellation might name an order that is already gone. So the generator plays each event
 * through a private engine as it goes, and always knows what is in the book.
 *
 * <p>That private engine only helps to CHOOSE events. It does not decide whether results are
 * correct: the benchmark still compares the naive and optimized engines with each other.
 *
 * <p><b>Prices.</b> All resting buys are below MID_PRICE and all resting sells are above it.
 * A resting order can therefore never trade on arrival.
 */
public final class EventStreamGenerator {

    static final int MID_PRICE = 100_000;

    private static final int MIN_RESTING_QUANTITY = 10;
    private static final int MAX_RESTING_QUANTITY = 100;
    private static final int AVERAGE_RESTING_QUANTITY =
            (MIN_RESTING_QUANTITY + MAX_RESTING_QUANTITY) / 2;

    // The smallest block in which 40/30/15/15 percent are whole numbers: 8, 6, 3 and 3.
    private static final int BLOCK = 20;

    private final int events;
    private final int activeScale;
    private final Random random;

    // Price levels available on each side. Growing this with the book keeps both many
    // distinct prices and about ten orders sharing each price.
    private final int levelsPerSide;

    private final MatchingEngine simulation = new OptimizedMatchingEngine();
    private final List<OrderEvent> stream;

    // Every order so far, where the order with ID n is at position n - 1.
    private final List<Order> allOrders = new ArrayList<>();

    // Orders that may be in the book. Filled ones are only cleared out when we come across
    // them, because searching for them after every trade would be slow.
    private final List<Order> possiblyActive = new ArrayList<>();

    // Totals for each side, indexed by OrderSide.ordinal() (BUY is 0, SELL is 1).
    private final int[] activeOrders = new int[2];
    private final long[] activeQuantity = new long[2];

    private EventStreamGenerator(BenchmarkSize size, long seed) {
        if (size.events() <= 0 || size.events() % BLOCK != 0) {
            throw new IllegalArgumentException("Events must be a positive multiple of " + BLOCK);
        }
        this.events = size.events();
        this.activeScale = size.activeScale();
        this.random = new Random(seed);
        this.levelsPerSide = Math.max(50, activeScale / 20);
        this.stream = new ArrayList<>(events);
        if (levelsPerSide >= MID_PRICE) {
            throw new IllegalArgumentException("Book is too large for the price range");
        }
    }

    public static List<OrderEvent> generate(BenchmarkSize size, long seed) {
        return new EventStreamGenerator(size, seed).run();
    }

    private List<OrderEvent> run() {
        // One block with the exact mix. Shuffling every block keeps the percentages exact
        // while still mixing the event types evenly through the whole stream.
        List<EventType> block = new ArrayList<>();
        for (EventType type : new EventType[] {EventType.RESTING, EventType.ADDITIONAL,
                EventType.MARKETABLE, EventType.CANCEL}) {
            block.addAll(Collections.nCopies(BLOCK * type.percent / 100, type));
        }
        while (stream.size() < events) {
            // The first block is not shuffled: the book needs orders before anything can
            // trade or be cancelled.
            if (!stream.isEmpty()) {
                Collections.shuffle(block, random);
            }
            for (EventType type : block) {
                switch (type) {
                    case RESTING -> addResting();
                    case ADDITIONAL -> addAdditional();
                    case MARKETABLE -> addMarketable();
                    case CANCEL -> addCancel();
                }
            }
        }
        return Collections.unmodifiableList(stream);
    }

    private void addResting() {
        OrderSide side = random.nextBoolean() ? OrderSide.BUY : OrderSide.SELL;
        // The smaller of two random numbers is more often small, so orders gather near the
        // middle of the market, as they do in a real book.
        int distance = 1 + Math.min(random.nextInt(levelsPerSide), random.nextInt(levelsPerSide));
        int price = side == OrderSide.BUY ? MID_PRICE - distance : MID_PRICE + distance;
        submit(EventType.RESTING, side, price, randomRestingQuantity());
    }

    private void addAdditional() {
        // Copying the price of an order in the book guarantees several orders at one price.
        Order existing = randomActiveOrder();
        submit(EventType.ADDITIONAL, existing.getSide(), existing.getPrice(),
                randomRestingQuantity());
    }

    private void addMarketable() {
        // Trade against the fuller side, so that neither side runs out of orders.
        OrderSide restingSide = activeOrders[OrderSide.BUY.ordinal()]
                > activeOrders[OrderSide.SELL.ordinal()] ? OrderSide.BUY : OrderSide.SELL;
        OrderSide side = restingSide == OrderSide.BUY ? OrderSide.SELL : OrderSide.BUY;

        int quantity;
        if (activeOrders[0] + activeOrders[1] > targetActiveOrders()) {
            // Too many orders in the book: send a large order. At least twice the average
            // is more than any single order holds, so it always trades with several.
            quantity = AVERAGE_RESTING_QUANTITY * (2 + random.nextInt(9));
        } else {
            // The book should grow: send a small order, which usually fills only part of
            // the first resting order.
            quantity = 1 + random.nextInt(MIN_RESTING_QUANTITY - 1);
        }
        // Never ask for more than exists. Otherwise the rest of this order would stay in the
        // book on the wrong side of MID_PRICE, and "resting" orders could trade with it.
        quantity = (int) Math.min(quantity, activeQuantity[restingSide.ordinal()]);

        // The limit reaches the far edge of the opposite side, so price never stops it.
        int limit = side == OrderSide.BUY ? MID_PRICE + levelsPerSide : MID_PRICE - levelsPerSide;
        submit(EventType.MARKETABLE, side, limit, quantity);
    }

    private void addCancel() {
        Order order = randomActiveOrder();
        activeOrders[order.getSide().ordinal()]--;
        activeQuantity[order.getSide().ordinal()] -= order.getRemainingQuantity();
        simulation.cancel(order.getId());
        stream.add(new OrderEvent(EventType.CANCEL, order.getId(), null, 0, 0));
    }

    /**
     * How full the book should be by now. It grows steadily for the first three quarters of
     * the stream and then stays at full size, so the engines also work on a full book.
     */
    private long targetActiveOrders() {
        long target = (long) activeScale * stream.size() * 4 / (events * 3L);
        return Math.max(BLOCK, Math.min(activeScale, target));
    }

    private int randomRestingQuantity() {
        return MIN_RESTING_QUANTITY
                + random.nextInt(MAX_RESTING_QUANTITY - MIN_RESTING_QUANTITY + 1);
    }

    /** Picks a random order that is really in the book, clearing out finished ones it meets. */
    private Order randomActiveOrder() {
        while (!possiblyActive.isEmpty()) {
            int index = random.nextInt(possiblyActive.size());
            Order order = possiblyActive.get(index);
            if (order.getStatus() == OrderStatus.ACTIVE) {
                return order;
            }
            // Move the last order into this gap. Unlike remove(index), nothing else shifts.
            Order last = possiblyActive.remove(possiblyActive.size() - 1);
            if (index < possiblyActive.size()) {
                possiblyActive.set(index, last);
            }
        }
        throw new IllegalStateException("The book is empty after " + stream.size() + " events");
    }

    /** Records the event, plays it, and updates our totals from the trades it caused. */
    private void submit(EventType type, OrderSide side, int price, int quantity) {
        OrderEvent event = new OrderEvent(type, allOrders.size() + 1, side, price, quantity);
        stream.add(event);
        Order order = event.newOrder();
        allOrders.add(order);

        for (Trade trade : simulation.submit(order)) {
            long restingId = side == OrderSide.BUY ? trade.sellOrderId() : trade.buyOrderId();
            Order resting = allOrders.get((int) restingId - 1);
            int restingSide = resting.getSide().ordinal();
            activeQuantity[restingSide] -= trade.quantity();
            // An order trades at most once per incoming order, so this counts it only once.
            if (resting.getStatus() == OrderStatus.FILLED) {
                activeOrders[restingSide]--;
            }
        }
        if (order.getStatus() == OrderStatus.ACTIVE) {
            activeOrders[side.ordinal()]++;
            activeQuantity[side.ordinal()] += order.getRemainingQuantity();
            possiblyActive.add(order);
        }
    }
}
