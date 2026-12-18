package com.aionn.platform.cache;

public final class CacheKeys {

    private CacheKeys() {
    }

    public static String scoped(String service, String key) {
        return service + ":" + key;
    }
}