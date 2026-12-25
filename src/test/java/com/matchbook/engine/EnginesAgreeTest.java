package com.matchbook.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.matchbook.model.OrderSide;
import com.matchbook.model.RestingOrder;
import com.matchbook.model.Trade;
import java.util.List;
import java.util.Random;
import java.util.stream.LongStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Proves that both engines give identical results for identical events.
 *
 * <p>The engines share no matching code, so it is unlikely that both make the same mistake.
 * There are three kinds of test, because each finds bugs the others can miss:
 * <ol>
 *   <li>Named edge cases: easy to read, and also check the expected answer.
 *   <li>Every possible short sequence: no small case can be forgotten.
 *   <li>Long random streams: large books and long histories.
 * </ol>
 */
class EnginesAgreeTest {

    private final EnginePair engines = new EnginePair();

    // ---- 1. Edge cases. Each runs twice: with sells resting, then with buys resting. ----

    private static OrderSide opposite(OrderSide side) {
        return side == OrderSide.BUY ? OrderSide.SELL : OrderSide.BUY;
    }

    /**
     * A price that is the given number of ticks less attractive than 100. A worse sell is
     * more expensive and a worse buy is lower, so one test can describe both sides.
     */
    private static int worseBy(int ticks, OrderSide side) {
        return side == OrderSide.SELL ? 100 + ticks : 100 - ticks;
    }

    private static Trade trade(OrderSide restingSide, long restingId, long incomingId,
            int price, int quantity) {
        return restingSide == OrderSide.SELL
                ? new Trade(incomingId, restingId, price, quantity)
                : new Trade(restingId, incomingId, price, quantity);
    }

    private List<Long> restingIds(OrderSide side) {
        return engines.restingOn(side).stream().map(RestingOrder::orderId).toList();
    }

    @ParameterizedTest
    @EnumSource(OrderSide.class)
    void ordersAtTheSamePriceTradeInArrivalOrder(OrderSide side) {
        for (int i = 0; i < 4; i++) {
            engines.submit(side, 100, 2);
        }
        assertEquals(List.of(trade(side, 1, 5, 100, 2), trade(side, 2, 5, 100, 2),
                trade(side, 3, 5, 100, 1)), engines.submit(opposite(side), 100, 5));
        engines.checkEverything();
        assertEquals(List.of(3L, 4L), restingIds(side));
    }

    // Order 1 is filled in three steps and must stay ahead of order 2 throughout.
    @ParameterizedTest
    @EnumSource(OrderSide.class)
    void repeatedPartialFillsKeepQueuePosition(OrderSide side) {
        engines.submit(side, 100, 10);
        engines.submit(side, 100, 10);
        assertEquals(List.of(trade(side, 1, 3, 100, 3)), engines.submit(opposite(side), 100, 3));
        engines.checkEverything();
        assertEquals(List.of(trade(side, 1, 4, 100, 4)), engines.submit(opposite(side), 100, 4));
        engines.checkEverything();
        assertEquals(List.of(trade(side, 1, 5, 100, 3), trade(side, 2, 5, 100, 2)),
                engines.submit(opposite(side), 100, 5));
        engines.checkEverything();
        assertEquals(8, engines.restingOn(side).get(0).remainingQuantity());
    }

    // Takes two orders at the best price, one at the next, and part of the last.
    @ParameterizedTest
    @EnumSource(OrderSide.class)
    void largeOrderConsumesSeveralOrdersAcrossLevels(OrderSide side) {
        engines.submit(side, worseBy(2, side), 5);
        engines.submit(side, worseBy(0, side), 2);
        engines.submit(side, worseBy(1, side), 3);
        engines.submit(side, worseBy(0, side), 4);
        assertEquals(List.of(
                trade(side, 2, 5, worseBy(0, side), 2),
                trade(side, 4, 5, worseBy(0, side), 4),
                trade(side, 3, 5, worseBy(1, side), 3),
                trade(side, 1, 5, worseBy(2, side), 1)),
                engines.submit(opposite(side), worseBy(5, side), 10));
        engines.checkEverything();
        assertEquals(List.of(1L), restingIds(side));
    }

    @ParameterizedTest
    @EnumSource(OrderSide.class)
    void cancellingFromTheMiddleKeepsTheQueueInOrder(OrderSide side) {
        for (int i = 0; i < 5; i++) {
            engines.submit(side, 100, 1);
        }
        assertTrue(engines.cancel(3));
        assertFalse(engines.cancel(3)); // a second cancellation must fail in both engines
        engines.checkEverything();
        assertEquals(List.of(1L, 2L, 4L, 5L), restingIds(side));
        assertEquals(List.of(trade(side, 1, 6, 100, 1), trade(side, 2, 6, 100, 1),
                trade(side, 4, 6, 100, 1)), engines.submit(opposite(side), 100, 3));
        engines.checkEverything();
    }

    // Empties the best level by trading, empties the next by cancelling, then reuses both.
    @ParameterizedTest
    @EnumSource(OrderSide.class)
    void emptiedPriceLevelsDisappearAndCanReturn(OrderSide side) {
        engines.submit(side, worseBy(0, side), 1);
        engines.submit(side, worseBy(1, side), 1);
        engines.submit(side, worseBy(2, side), 1);
        engines.submit(opposite(side), worseBy(0, side), 1);
        engines.checkEverything();
        assertTrue(engines.cancel(2));
        engines.checkEverything();
        assertEquals(List.of(3L), restingIds(side));

        engines.submit(side, worseBy(1, side), 1); // ID 5
        engines.submit(side, worseBy(0, side), 1); // ID 6
        engines.checkEverything();
        assertEquals(List.of(6L, 5L, 3L), restingIds(side));
    }

    // The incoming order misses the best price by just one tick.
    @ParameterizedTest
    @EnumSource(OrderSide.class)
    void incompatibleOrderRestsWithoutTrading(OrderSide side) {
        engines.submit(side, worseBy(1, side), 5);
        assertEquals(List.of(), engines.submit(opposite(side), worseBy(0, side), 5));
        engines.checkEverything();
        assertEquals(List.of(1L), restingIds(side));
        assertEquals(List.of(2L), restingIds(opposite(side)));
    }

    // ---- 2. Every possible short sequence ----

    /**
     * Tries all 100,000 sequences of 5 events chosen from 10 possible events.
     *
     * <p>The events are BUY or SELL, at price 100 or 101, for quantity 1 or 2 (8 choices),
     * plus cancelling order 1 or order 2. Five events are enough to queue three orders,
     * cancel the middle one, and then trade with the other two.
     */
    @Test
    void everyShortSequenceAgrees() {
        final int choices = 10;
        final int length = 5;
        final int sequences = 100_000; // choices to the power of length

        for (int sequence = 0; sequence < sequences; sequence++) {
            EnginePair pair = new EnginePair();
            // Each decimal digit of the sequence number picks one event.
            int digits = sequence;
            for (int i = 0; i < length; i++) {
                int choice = digits % choices;
                digits /= choices;
                if (choice < 8) {
                    // The three binary digits of 0 to 7 give side, price and quantity.
                    OrderSide side = (choice & 1) == 0 ? OrderSide.BUY : OrderSide.SELL;
                    int price = (choice & 2) == 0 ? 100 : 101;
                    int quantity = (choice & 4) == 0 ? 1 : 2;
                    pair.submit(side, price, quantity);
                } else {
                    pair.cancel(choice - 7); // 8 and 9 cancel order 1 and order 2
                }
                pair.checkEverything();
            }
        }
    }

    // ---- 3. Long random streams ----

    /** Different kinds of market, because each puts stress on a different part of an engine. */
    private enum Market {
        BALANCED(30, 20, 20),
        CROWDED_PRICES(2, 20, 20), // few prices, so long queues at each one
        SPARSE_PRICES(500, 20, 20), // many prices, so levels often appear and disappear
        MANY_CANCELLATIONS(30, 45, 20),
        LARGE_ORDERS(30, 20, 200);

        final int priceRange; // ticks either side of the centre price
        final int cancelPercent;
        final int maxQuantity;

        Market(int priceRange, int cancelPercent, int maxQuantity) {
            this.priceRange = priceRange;
            this.cancelPercent = cancelPercent;
            this.maxQuantity = maxQuantity;
        }
    }

    static Stream<Arguments> randomStreams() {
        return Stream.of(Market.values()).flatMap(market ->
                LongStream.rangeClosed(1, 4).mapToObj(seed -> Arguments.of(market, seed)));
    }

    @ParameterizedTest
    @MethodSource("randomStreams")
    void randomStreamsAgree(Market market, long seed) {
        // The same seed always gives the same events, so any failure can be repeated.
        Random random = new Random(seed);
        int successfulCancels = 0;
        int failedCancels = 0;
        int ordersWithoutTrades = 0;
        int ordersWithSeveralTrades = 0;

        for (int event = 1; event <= 4_000; event++) {
            int submitted = engines.ordersSubmitted();
            if (submitted > 0 && random.nextInt(100) < market.cancelPercent) {
                // Any earlier ID: it may be resting, filled or already cancelled.
                if (engines.cancel(1 + random.nextInt(submitted))) {
                    successfulCancels++;
                } else {
                    failedCancels++;
                }
            } else {
                OrderSide side = random.nextBoolean() ? OrderSide.BUY : OrderSide.SELL;
                int price = 1_000 - market.priceRange + random.nextInt(2 * market.priceRange + 1);
                // Mostly small orders, with one in ten up to ten times larger.
                int limit = random.nextInt(10) == 0 ? 10 * market.maxQuantity : market.maxQuantity;
                int trades = engines.submit(side, price, 1 + random.nextInt(limit)).size();
                if (trades == 0) {
                    ordersWithoutTrades++;
                } else if (trades > 1) {
                    ordersWithSeveralTrades++;
                }
            }
            // Results and best prices are compared on every event; the whole state is not,
            // because copying it each time would make the test very slow.
            if (event % 100 == 0) {
                engines.checkEverything();
            }
        }

        // Guard against a useless test: every kind of event must really have happened.
        assertTrue(successfulCancels > 0, "no successful cancellations");
        assertTrue(failedCancels > 0, "no failed cancellations");
        assertTrue(ordersWithoutTrades > 0, "no unmatched orders");
        assertTrue(ordersWithSeveralTrades > 0, "no order traded more than once");
    }
}
