package com.matchbook.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.matchbook.model.Order;
import com.matchbook.model.OrderBookSnapshot;
import com.matchbook.model.OrderSide;
import com.matchbook.model.OrderStatus;
import com.matchbook.model.RestingOrder;
import com.matchbook.model.Trade;
import java.util.List;
import java.util.OptionalInt;
import java.util.Random;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * The rules every MatchingEngine must obey, written once and run against each engine.
 *
 * <p>This class is abstract, so JUnit does not run it by itself. Each engine gets a small
 * test class that extends it and implements createEngine(). That class inherits every test
 * below, so both engines are held to exactly the same behavior.
 *
 * <p>It is public only so that test classes in the engines' own packages can extend it.
 */
public abstract class MatchingEngineContractTest {

    private MatchingEngine engine;

    // Gives each submitted order the next arrival number: 1, 2, 3...
    private long nextTimestamp;

    /** Returns a new, empty engine of the kind being tested. */
    protected abstract MatchingEngine createEngine();

    // A fresh engine for every test, so one test can never affect another.
    @BeforeEach
    void setUp() {
        engine = createEngine();
        nextTimestamp = 1;
    }

    private List<Trade> buy(long id, int price, int quantity) {
        return engine.submit(new Order(id, OrderSide.BUY, price, quantity, nextTimestamp++));
    }

    private List<Trade> sell(long id, int price, int quantity) {
        return engine.submit(new Order(id, OrderSide.SELL, price, quantity, nextTimestamp++));
    }

    private static OrderBookSnapshot book(List<RestingOrder> bids, List<RestingOrder> asks) {
        return new OrderBookSnapshot(bids, asks);
    }

    // ---- Empty book and resting orders ----

    @Test
    void newEngineIsEmpty() {
        assertEquals(OptionalInt.empty(), engine.bestBid());
        assertEquals(OptionalInt.empty(), engine.bestAsk());
        assertEquals(book(List.of(), List.of()), engine.orderBook());
        assertEquals(List.of(), engine.trades());
    }

    @Test
    void incompatibleOrdersRestWithoutTrading() {
        assertEquals(List.of(), buy(1, 99, 5));
        assertEquals(List.of(), sell(2, 100, 6));
        assertEquals(OptionalInt.of(99), engine.bestBid());
        assertEquals(OptionalInt.of(100), engine.bestAsk());
        assertEquals(book(List.of(new RestingOrder(1, 99, 5, 1)),
                List.of(new RestingOrder(2, 100, 6, 2))), engine.orderBook());
    }

    // Prices are deliberately submitted out of order, with a tie on each side.
    @Test
    void bookIsListedInPriceThenTimePriority() {
        buy(1, 98, 1);
        buy(2, 99, 1);
        buy(3, 97, 1);
        buy(4, 99, 1);
        sell(5, 102, 1);
        sell(6, 101, 1);
        sell(7, 103, 1);
        sell(8, 101, 1);
        assertEquals(List.of(2L, 4L, 1L, 3L),
                engine.orderBook().bids().stream().map(RestingOrder::orderId).toList());
        assertEquals(List.of(6L, 8L, 5L, 7L),
                engine.orderBook().asks().stream().map(RestingOrder::orderId).toList());
    }

    @Test
    void emptyBookAcceptsQueriesCancelsAndAFirstOrder() {
        assertFalse(engine.cancel(1));
        assertEquals(List.of(), buy(1, 100, 5));
        assertEquals(OptionalInt.of(100), engine.bestBid());
        assertEquals(OptionalInt.empty(), engine.bestAsk());
    }

    @Test
    void bookCanBeUsedAgainAfterItEmpties() {
        sell(1, 100, 5);
        buy(2, 100, 5);
        assertEquals(OptionalInt.empty(), engine.bestAsk());
        sell(3, 100, 2);
        assertEquals(OptionalInt.of(100), engine.bestAsk());
        assertEquals(List.of(new Trade(4, 3, 100, 2)), buy(4, 100, 2));
    }

    // ---- Matching ----

    // Example 1 from the project brief: S1=1, S2=2, S3=3, B1=4.
    @Test
    void briefExample1IncomingBuy() {
        sell(1, 100, 5);
        sell(2, 100, 4);
        sell(3, 101, 6);
        assertEquals(List.of(new Trade(4, 1, 100, 5), new Trade(4, 2, 100, 2)), buy(4, 101, 7));
        assertEquals(book(List.of(), List.of(new RestingOrder(2, 100, 2, 2),
                new RestingOrder(3, 101, 6, 3))), engine.orderBook());
        assertEquals(OptionalInt.of(100), engine.bestAsk());
        assertEquals(OptionalInt.empty(), engine.bestBid());
    }

    // Example 2 from the project brief: B1=1, B2=2, B3=3, S1=4.
    @Test
    void briefExample2IncomingSell() {
        buy(1, 100, 3);
        buy(2, 100, 4);
        buy(3, 99, 5);
        assertEquals(List.of(new Trade(1, 4, 100, 3), new Trade(2, 4, 100, 1)), sell(4, 99, 4));
        assertEquals(book(List.of(new RestingOrder(2, 100, 3, 2),
                new RestingOrder(3, 99, 5, 3)), List.of()), engine.orderBook());
        assertEquals(OptionalInt.of(100), engine.bestBid());
        assertEquals(OptionalInt.empty(), engine.bestAsk());
    }

    // The boundary case: "greater than or EQUAL", so equal prices must trade.
    @Test
    void equalPricesTrade() {
        sell(1, 100, 5);
        assertEquals(List.of(new Trade(2, 1, 100, 5)), buy(2, 100, 5));
        assertEquals(book(List.of(), List.of()), engine.orderBook());
    }

    // The worst price arrives first, so an engine that ignored price would fail here.
    @Test
    void largeBuyTakesCheapestSellsFirstThenRests() {
        sell(1, 102, 2);
        sell(2, 100, 2);
        sell(3, 101, 2);
        sell(4, 105, 2);
        assertEquals(List.of(new Trade(5, 2, 100, 2), new Trade(5, 3, 101, 2),
                new Trade(5, 1, 102, 2)), buy(5, 103, 10));
        // 10 - 6 = 4 units rest at the buyer's own limit; the sell at 105 is too expensive.
        assertEquals(book(List.of(new RestingOrder(5, 103, 4, 5)),
                List.of(new RestingOrder(4, 105, 2, 4))), engine.orderBook());
    }

    @Test
    void largeSellTakesHighestBuysFirstThenRests() {
        buy(1, 98, 2);
        buy(2, 100, 2);
        buy(3, 99, 2);
        buy(4, 95, 2);
        assertEquals(List.of(new Trade(2, 5, 100, 2), new Trade(3, 5, 99, 2),
                new Trade(1, 5, 98, 2)), sell(5, 97, 10));
        assertEquals(book(List.of(new RestingOrder(4, 95, 2, 4)),
                List.of(new RestingOrder(5, 97, 4, 5))), engine.orderBook());
    }

    @Test
    void partiallyFilledRestingOrderKeepsItsPlaceInTheQueue() {
        sell(1, 100, 5);
        sell(2, 100, 5);
        buy(3, 100, 2);
        // Order 1 has 3 left and is still first, ahead of order 2.
        assertEquals(List.of(new Trade(4, 1, 100, 3), new Trade(4, 2, 100, 1)), buy(4, 100, 4));
    }

    @Test
    void samePriceSellsTradeOldestFirst() {
        sell(1, 100, 1);
        sell(2, 100, 1);
        sell(3, 100, 1);
        assertEquals(List.of(new Trade(4, 1, 100, 1), new Trade(4, 2, 100, 1),
                new Trade(4, 3, 100, 1)), buy(4, 100, 3));
    }

    @Test
    void samePriceBuysTradeOldestFirst() {
        buy(1, 100, 1);
        buy(2, 100, 1);
        buy(3, 100, 1);
        assertEquals(List.of(new Trade(1, 4, 100, 1), new Trade(2, 4, 100, 1),
                new Trade(3, 4, 100, 1)), sell(4, 100, 3));
    }

    // Leftover quantity becomes a normal resting order, so later trades use ITS price.
    @Test
    void leftoverQuantityCanTradeLaterAtItsOwnPrice() {
        sell(1, 100, 2);
        buy(2, 105, 5);
        assertEquals(List.of(new Trade(2, 3, 105, 3)), sell(3, 101, 3));
        assertEquals(book(List.of(), List.of()), engine.orderBook());
    }

    @Test
    void submittedOrdersAreUpdatedAsTheyFill() {
        Order resting = new Order(1, OrderSide.SELL, 100, 5, 1);
        Order incoming = new Order(2, OrderSide.BUY, 100, 3, 2);
        engine.submit(resting);
        engine.submit(incoming);
        assertEquals(OrderStatus.FILLED, incoming.getStatus());
        assertEquals(OrderStatus.ACTIVE, resting.getStatus());
        assertEquals(2, resting.getRemainingQuantity());
    }

    // ---- Cancelling ----

    @Test
    void cancellingFromTheMiddleOfAQueueKeepsTheOthersInOrder() {
        sell(1, 100, 1);
        sell(2, 100, 1);
        sell(3, 100, 1);
        assertTrue(engine.cancel(2));
        assertEquals(List.of(new Trade(4, 1, 100, 1), new Trade(4, 3, 100, 1)), buy(4, 100, 2));
    }

    @Test
    void cancellingTheOnlyOrderAtTheBestPriceRevealsTheNextPrice() {
        buy(1, 99, 1);
        buy(2, 98, 1);
        sell(3, 101, 1);
        sell(4, 102, 1);
        assertTrue(engine.cancel(1));
        assertTrue(engine.cancel(3));
        assertEquals(OptionalInt.of(98), engine.bestBid());
        assertEquals(OptionalInt.of(102), engine.bestAsk());
    }

    @Test
    void cancellingAPartiallyFilledOrderKeepsItsTrades() {
        Order resting = new Order(1, OrderSide.SELL, 100, 5, nextTimestamp++);
        engine.submit(resting);
        buy(2, 100, 2);
        assertTrue(engine.cancel(1));
        assertEquals(OrderStatus.CANCELLED, resting.getStatus());
        assertEquals(book(List.of(), List.of()), engine.orderBook());
        assertEquals(List.of(new Trade(2, 1, 100, 2)), engine.trades());
    }

    @Test
    void cancelReturnsFalseWhenTheOrderIsNotResting() {
        assertFalse(engine.cancel(999)); // never existed
        sell(1, 100, 1);
        buy(2, 100, 1);
        assertFalse(engine.cancel(1)); // filled while resting
        assertFalse(engine.cancel(2)); // filled on arrival
        sell(3, 100, 1);
        assertTrue(engine.cancel(3));
        assertFalse(engine.cancel(3)); // already cancelled
    }

    // The incoming buy would match if the cancelled sell were still in the book.
    @Test
    void cancelledOrderNeverTrades() {
        sell(1, 100, 5);
        assertTrue(engine.cancel(1));
        assertEquals(List.of(), buy(2, 100, 5));
        assertEquals(book(List.of(new RestingOrder(2, 100, 5, 2)), List.of()),
                engine.orderBook());
    }

    // ---- Rejected orders ----

    @Test
    void rejectedOrdersLeaveTheEngineUnchanged() {
        sell(1, 100, 5);
        OrderBookSnapshot before = engine.orderBook();

        // Each bad order would trade if it were accepted, so a missing check is noticed.
        Order duplicateId = new Order(1, OrderSide.BUY, 100, 1, 2);
        Order repeatedTimestamp = new Order(2, OrderSide.BUY, 100, 1, 1);
        Order partlyFilled = new Order(3, OrderSide.BUY, 100, 2, 2);
        partlyFilled.fill(1);
        Order cancelled = new Order(4, OrderSide.BUY, 100, 1, 2);
        cancelled.cancel();

        assertThrows(NullPointerException.class, () -> engine.submit(null));
        for (Order bad : List.of(duplicateId, repeatedTimestamp, partlyFilled, cancelled)) {
            assertThrows(IllegalArgumentException.class, () -> engine.submit(bad), bad.toString());
        }
        assertEquals(before, engine.orderBook());
        assertEquals(List.of(), engine.trades());

        // A rejected order must not use up its ID or timestamp either.
        assertEquals(List.of(new Trade(2, 1, 100, 1)),
                engine.submit(new Order(2, OrderSide.BUY, 100, 1, 2)));
    }

    @Test
    void idsCannotBeReusedAfterAnOrderIsFinished() {
        sell(1, 100, 1);
        buy(2, 100, 1);
        sell(3, 100, 1);
        engine.cancel(3);
        for (long usedId = 1; usedId <= 3; usedId++) {
            long id = usedId;
            assertThrows(IllegalArgumentException.class, () -> buy(id, 50, 1));
        }
    }

    // ---- Returned data ----

    @Test
    void tradesHoldsTheFullHistoryInOrder() {
        sell(1, 100, 1);
        buy(2, 100, 1);
        sell(3, 101, 1);
        buy(4, 101, 1);
        assertEquals(List.of(new Trade(2, 1, 100, 1), new Trade(4, 3, 101, 1)), engine.trades());
    }

    @Test
    void returnedDataDoesNotChangeLater() {
        sell(1, 100, 5);
        OrderBookSnapshot earlierBook = engine.orderBook();
        List<Trade> earlierTrades = engine.trades();
        List<Trade> firstResult = buy(2, 100, 1);
        buy(3, 100, 1);
        assertEquals(List.of(new RestingOrder(1, 100, 5, 1)), earlierBook.asks());
        assertEquals(List.of(), earlierTrades);
        assertEquals(List.of(new Trade(2, 1, 100, 1)), firstResult);
    }

    @Test
    void returnedTradeListsCannotBeModified() {
        sell(1, 100, 5);
        List<Trade> result = buy(2, 100, 1);
        assertThrows(UnsupportedOperationException.class, () -> result.remove(0));
        assertThrows(UnsupportedOperationException.class, () -> engine.trades().remove(0));
    }

    // ---- Rules that must hold after every event ----

    /**
     * Runs many random events and checks facts that are always true, whatever the events are.
     * This can catch combinations that nobody thought to write a test for.
     */
    @Test
    void randomEventsNeverBreakTheBasicRules() {
        // A fixed seed gives the same "random" events each run, so a failure is repeatable.
        Random random = new Random(42);
        long submitted = 0;
        long cancelled = 0;

        for (int id = 1; id <= 3_000; id++) {
            int price = 90 + random.nextInt(21); // a narrow range causes many ties and trades
            int quantity = 1 + random.nextInt(20);
            if (random.nextBoolean()) {
                buy(id, price, quantity);
            } else {
                sell(id, price, quantity);
            }
            submitted += quantity;

            if (random.nextInt(4) == 0) {
                long before = restingQuantity();
                engine.cancel(1 + random.nextInt(id));
                cancelled += before - restingQuantity();
            }

            // Rule 1: the best buy is below the best sell, or those two should have traded.
            if (engine.bestBid().isPresent() && engine.bestAsk().isPresent()) {
                assertTrue(engine.bestBid().getAsInt() < engine.bestAsk().getAsInt(),
                        "Book is crossed after order " + id);
            }
            // Rule 2: no units appear or vanish. Each traded unit counts twice, because it
            // uses up one unit from a buy order and one from a sell order.
            long traded = engine.trades().stream().mapToLong(Trade::quantity).sum();
            assertEquals(submitted, 2 * traded + cancelled + restingQuantity(),
                    "Quantities do not add up after order " + id);
        }
        // Make sure the test really exercised trading and cancelling.
        assertFalse(engine.trades().isEmpty());
        assertTrue(cancelled > 0);
    }

    private long restingQuantity() {
        OrderBookSnapshot book = engine.orderBook();
        long bids = book.bids().stream().mapToLong(RestingOrder::remainingQuantity).sum();
        long asks = book.asks().stream().mapToLong(RestingOrder::remainingQuantity).sum();
        return bids + asks;
    }
}
