package com.matchbook.model;

import java.util.Objects;

/**
 * A limit order, either incoming or resting in the book.
 *
 * <p>There is one class for both cases because they are the same thing at different
 * moments: an incoming order that is not fully matched becomes a resting order.
 *
 * <p>This class only protects its own data. Deciding WHICH orders trade is the engine's job.
 *
 * <p>Important: an order changes as it fills. Each engine must therefore be given its OWN
 * Order objects. If two engines shared one object, a fill in the first engine would
 * also change the order inside the second, and their results could not be compared.
 */
public final class Order {

    // These fields are final: an order's identity and terms never change after it arrives.
    private final long id;
    private final OrderSide side;

    // Price in whole ticks (for example, 1 tick = 1 paisa, so Rs 100.50 is 10050).
    // int is exact, while double is not: in Java, 0.1 + 0.2 == 0.3 is false.
    private final int price;

    private final int originalQuantity;

    // Arrival order, where smaller means earlier. We use a counter instead of the system
    // clock because two orders can share a clock reading, and a counter is repeatable.
    private final long timestamp;

    // Only these two fields change, and only through fill() and cancel() below.
    private int remainingQuantity;
    private OrderStatus status;

    /**
     * Creates a new ACTIVE order with nothing filled yet.
     *
     * @throws IllegalArgumentException if price or quantity is not positive
     * @throws NullPointerException if side is null
     */
    public Order(long id, OrderSide side, int price, int quantity, long timestamp) {
        // Reject bad data here, so the engines can trust every order they receive.
        if (price <= 0) {
            throw new IllegalArgumentException("Price must be positive, but was " + price);
        }
        if (quantity <= 0) {
            throw new IllegalArgumentException("Quantity must be positive, but was " + quantity);
        }
        this.id = id;
        this.side = Objects.requireNonNull(side, "side");
        this.price = price;
        this.originalQuantity = quantity;
        this.timestamp = timestamp;
        this.remainingQuantity = quantity;
        this.status = OrderStatus.ACTIVE;
    }

    /**
     * Records that part or all of this order has traded.
     *
     * <p>Quantity and status change together here, so they can never disagree
     * (for example, an order with 0 remaining that still says ACTIVE).
     *
     * @throws IllegalStateException if the order is already filled or cancelled
     * @throws IllegalArgumentException if quantity is not between 1 and the remaining quantity
     */
    public void fill(int quantity) {
        requireActive("fill");
        // Overfilling would mean trading units that do not exist, so fail loudly.
        if (quantity <= 0 || quantity > remainingQuantity) {
            throw new IllegalArgumentException("Cannot fill " + quantity + " of order " + id
                    + ", which has " + remainingQuantity + " remaining");
        }
        remainingQuantity -= quantity;
        if (remainingQuantity == 0) {
            status = OrderStatus.FILLED;
        }
    }

    /**
     * Marks this order as cancelled. Removing it from the book is the engine's job.
     *
     * <p>The remaining quantity is kept, so we can still see how much never traded.
     *
     * @throws IllegalStateException if the order is already filled or cancelled
     */
    public void cancel() {
        requireActive("cancel");
        status = OrderStatus.CANCELLED;
    }

    // Shared check, because both operations are only legal while the order is ACTIVE.
    private void requireActive(String action) {
        if (status != OrderStatus.ACTIVE) {
            throw new IllegalStateException("Cannot " + action + " order " + id + ": it is " + status);
        }
    }

    // There are getters but no setters: outside code can look, but must use fill() or cancel().

    public long getId() {
        return id;
    }

    public OrderSide getSide() {
        return side;
    }

    public int getPrice() {
        return price;
    }

    public int getOriginalQuantity() {
        return originalQuantity;
    }

    public int getRemainingQuantity() {
        return remainingQuantity;
    }

    public long getTimestamp() {
        return timestamp;
    }

    public OrderStatus getStatus() {
        return status;
    }

    /** Readable text for debugging and for test failure messages. */
    @Override
    public String toString() {
        return "Order{id=" + id + ", " + side + ", price=" + price + ", remaining="
                + remainingQuantity + "/" + originalQuantity + ", t=" + timestamp + ", " + status + "}";
    }
}
