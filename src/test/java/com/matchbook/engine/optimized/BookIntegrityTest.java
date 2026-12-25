package com.matchbook.engine.optimized;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.matchbook.model.Order;
import com.matchbook.model.OrderSide;
import com.matchbook.model.OrderStatus;
import java.lang.reflect.Field;
import java.util.Map;
import java.util.Random;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Looks inside the optimized engine to check that its structures always agree.
 *
 * <p>The other tests only see results. A stale entry in the ID map, for example, could waste
 * memory for a long time before it caused a wrong result.
 *
 * <p>The fields are private, so this test reads them with reflection. That keeps the engine
 * free of methods that exist only for testing. If a field is renamed, update it here too.
 */
class BookIntegrityTest {

    private final OptimizedMatchingEngine engine = new OptimizedMatchingEngine();

    @ParameterizedTest
    @ValueSource(longs = {1, 2, 3})
    void structuresAgreeAfterEveryEvent(long seed) throws ReflectiveOperationException {
        Random random = new Random(seed);
        int nextId = 1;
        for (int event = 0; event < 4_000; event++) {
            if (nextId > 1 && random.nextInt(4) == 0) {
                engine.cancel(1 + random.nextInt(nextId - 1));
            } else {
                OrderSide side = random.nextBoolean() ? OrderSide.BUY : OrderSide.SELL;
                int price = 90 + random.nextInt(21);
                engine.submit(new Order(nextId, side, price, 1 + random.nextInt(40), nextId));
                nextId++;
            }
            checkStructures();
        }
    }

    @Test
    void nothingIsLeftBehindWhenTheBookEmpties() throws ReflectiveOperationException {
        // IDs 1 to 5 rest on five sell levels, and 6 to 10 on five buy levels.
        for (int i = 1; i <= 10; i++) {
            OrderSide side = i <= 5 ? OrderSide.SELL : OrderSide.BUY;
            engine.submit(new Order(i, side, side == OrderSide.SELL ? 100 + i : 100 - i, 2, i));
        }
        assertEquals(10, ordersById().size());
        engine.submit(new Order(11, OrderSide.BUY, 200, 10, 11)); // buys every sell
        for (int id = 6; id <= 10; id++) {
            assertTrue(engine.cancel(id));
        }
        assertTrue(levels("asks").isEmpty(), "sell levels left behind");
        assertTrue(levels("bids").isEmpty(), "buy levels left behind");
        assertTrue(ordersById().isEmpty(), "stale orders in the ID map");
    }

    private void checkStructures() throws ReflectiveOperationException {
        Map<Long, Order> byId = ordersById();
        int inLevels = checkSide(levels("bids"), OrderSide.BUY, byId)
                + checkSide(levels("asks"), OrderSide.SELL, byId);
        // checkSide proves that every queued order is in the map. Equal sizes then prove the
        // opposite too: the map holds nothing that is not queued.
        assertEquals(inLevels, byId.size(), "stale orders in the ID map");
    }

    private static int checkSide(Map<Integer, Map<Long, Order>> levels, OrderSide side,
            Map<Long, Order> byId) {
        int count = 0;
        for (Map.Entry<Integer, Map<Long, Order>> level : levels.entrySet()) {
            assertFalse(level.getValue().isEmpty(), "empty level at " + level.getKey());
            long previousTimestamp = 0;
            for (Order order : level.getValue().values()) {
                assertEquals(OrderStatus.ACTIVE, order.getStatus());
                assertTrue(order.getRemainingQuantity() > 0, order.toString());
                assertEquals(side, order.getSide());
                assertEquals(level.getKey(), order.getPrice());
                assertTrue(order.getTimestamp() > previousTimestamp, "not in FIFO order: " + order);
                assertSame(order, byId.get(order.getId()));
                previousTimestamp = order.getTimestamp();
                count++;
            }
        }
        return count;
    }

    private Map<Long, Order> ordersById() throws ReflectiveOperationException {
        return read("restingById");
    }

    private Map<Integer, Map<Long, Order>> levels(String field) throws ReflectiveOperationException {
        return read(field);
    }

    // Java cannot check the type of a field read this way, so we promise that it is right.
    @SuppressWarnings("unchecked")
    private <V> V read(String name) throws ReflectiveOperationException {
        Field field = OptimizedMatchingEngine.class.getDeclaredField(name);
        field.setAccessible(true);
        return (V) field.get(engine);
    }
}
