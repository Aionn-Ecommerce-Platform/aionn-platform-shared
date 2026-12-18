package com.aionn.platform.testing;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SmokeAssertionsTest {

    @Test
    void checksBlank() {
        assertDoesNotThrow(() -> SmokeAssertions.requireNonBlank("ok"));
        assertThrows(AssertionError.class, () -> SmokeAssertions.requireNonBlank(" "));
    }
}