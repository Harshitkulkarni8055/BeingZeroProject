package com.matchbook.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

/** Checks the rules an Order enforces on itself. */
class OrderTest {

    // Every test starts from the same simple order: BUY 10 units at price 100.
    private final Order order = new Order(1, OrderSide.BUY, 100, 10, 1);

    @Test
    void newOrderIsActiveWithFullQuantityRemaining() {
        assertEquals(OrderStatus.ACTIVE, order.getStatus());
        assertEquals(10, order.getRemainingQuantity());
    }

    @Test
    void partialFillReducesQuantityButStaysActive() {
        order.fill(4);
        assertEquals(6, order.getRemainingQuantity());
        assertEquals(10, order.getOriginalQuantity());
        assertEquals(OrderStatus.ACTIVE, order.getStatus());
    }

    @Test
    void orderBecomesFilledOnlyWhenNothingRemains() {
        order.fill(4);
        order.fill(6);
        assertEquals(0, order.getRemainingQuantity());
        assertEquals(OrderStatus.FILLED, order.getStatus());
    }

    @Test
    void invalidFillIsRejectedAndChangesNothing() {
        assertThrows(IllegalArgumentException.class, () -> order.fill(11));
        assertThrows(IllegalArgumentException.class, () -> order.fill(0));
        assertThrows(IllegalArgumentException.class, () -> order.fill(-1));
        assertEquals(10, order.getRemainingQuantity());
        assertEquals(OrderStatus.ACTIVE, order.getStatus());
    }

    @Test
    void cancelAfterPartialFillKeepsTheUntradedQuantity() {
        order.fill(4);
        order.cancel();
        assertEquals(OrderStatus.CANCELLED, order.getStatus());
        assertEquals(6, order.getRemainingQuantity());
    }

    @Test
    void cancelledOrderIsFinal() {
        order.cancel();
        assertThrows(IllegalStateException.class, () -> order.fill(1));
        assertThrows(IllegalStateException.class, order::cancel);
    }

    @Test
    void filledOrderIsFinal() {
        order.fill(10);
        assertThrows(IllegalStateException.class, () -> order.fill(1));
        assertThrows(IllegalStateException.class, order::cancel);
    }

    @Test
    void invalidOrdersCannotBeCreated() {
        assertThrows(IllegalArgumentException.class, () -> new Order(1, OrderSide.BUY, 0, 10, 1));
        assertThrows(IllegalArgumentException.class, () -> new Order(1, OrderSide.BUY, 100, 0, 1));
        assertThrows(NullPointerException.class, () -> new Order(1, null, 100, 10, 1));
    }
}
