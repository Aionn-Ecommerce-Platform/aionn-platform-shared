package com.aionn.platform.kernel;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MoneyTest {

    @Test
    void createsMoney() {
        assertEquals("VND", Money.of(10_000, "VND").currency());
    }

    @Test
    void rejectsInvalidCurrency() {
        assertThrows(IllegalArgumentException.class, () -> Money.of(1, "VN"));
    }
}