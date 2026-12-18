package com.aionn.platform.cache;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CacheKeysTest {

    @Test
    void scopesKeyByService() {
        assertEquals("catalog:product:1", CacheKeys.scoped("catalog", "product:1"));
    }
}