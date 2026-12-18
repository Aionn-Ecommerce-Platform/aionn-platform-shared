package com.aionn.platform.observability;

public record ServiceTags(String service, String environment) {

    public static ServiceTags local(String service) {
        return new ServiceTags(service, "local");
    }
}