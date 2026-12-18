package com.aionn.platform.security;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class IdentityHeadersTest {

    @Test
    void exposesHeaderNames() {
        assertEquals("X-User-Id", IdentityHeaders.USER_ID);
    }
}