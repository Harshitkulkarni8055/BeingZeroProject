package com.matchbook.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class OrderBookSnapshotTest {

    private final RestingOrder first = new RestingOrder(1, 100, 5, 1);
    private final RestingOrder second = new RestingOrder(2, 100, 5, 2);

    @Test
    void changingTheSourceListDoesNotChangeTheSnapshot() {
        List<RestingOrder> source = new ArrayList<>(List.of(first));
        OrderBookSnapshot snapshot = new OrderBookSnapshot(source, List.of());
        source.clear();
        assertEquals(List.of(first), snapshot.bids());
    }

    @Test
    void listsCannotBeModified() {
        OrderBookSnapshot snapshot = new OrderBookSnapshot(List.of(first), List.of(second));
        assertThrows(UnsupportedOperationException.class, () -> snapshot.bids().clear());
        assertThrows(UnsupportedOperationException.class, () -> snapshot.asks().clear());
    }

    // Order matters: the same orders in a different priority are a different book.
    @Test
    void equalityDependsOnContentAndPriority() {
        OrderBookSnapshot book = new OrderBookSnapshot(List.of(first, second), List.of());
        assertEquals(new OrderBookSnapshot(List.of(first, second), List.of()), book);
        assertNotEquals(new OrderBookSnapshot(List.of(second, first), List.of()), book);
    }
}
