package com.aionn.platform.testing;

public final class SmokeAssertions {

    private SmokeAssertions() {
    }

    public static void requireNonBlank(String value) {
        if (value == null || value.isBlank()) {
            throw new AssertionError("value must not be blank");
        }
    }
}