package com.matchbook.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class TradeTest {

    // We will rely on this to compare the trade logs of the two engines.
    @Test
    void tradesWithTheSameValuesAreEqual() {
        assertEquals(new Trade(1, 2, 100, 5), new Trade(1, 2, 100, 5));
    }

    @Test
    void invalidTradesCannotBeCreated() {
        assertThrows(IllegalArgumentException.class, () -> new Trade(1, 2, 0, 5));
        assertThrows(IllegalArgumentException.class, () -> new Trade(1, 2, 100, 0));
    }
}
