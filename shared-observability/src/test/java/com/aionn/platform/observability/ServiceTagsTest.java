package com.aionn.platform.observability;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ServiceTagsTest {

    @Test
    void createsLocalTags() {
        assertEquals("local", ServiceTags.local("catalog").environment());
    }
}