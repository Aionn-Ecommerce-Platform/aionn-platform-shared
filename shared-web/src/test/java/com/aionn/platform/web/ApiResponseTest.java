package com.aionn.platform.web;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

class ApiResponseTest {

    @Test
    void okWrapsData() {
        assertTrue(ApiResponse.ok("value").success());
    }
}