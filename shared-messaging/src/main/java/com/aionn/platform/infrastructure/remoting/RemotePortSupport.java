package com.aionn.platform.infrastructure.remoting;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jdk8.Jdk8Module;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class RemotePortSupport {

    static final ObjectMapper MAPPER = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .registerModule(new Jdk8Module())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);

    private static final Map<String, Integer> DEFAULT_PORTS = Map.of(
            "identity", 8081,
            "catalog", 8082,
            "inventory", 8083,
            "ordering", 8084,
            "payment", 8085,
            "shipping", 8086,
            "promotion", 8087,
            "notification", 8088,
            "recommendation", 8089,
            "chat", 8090);

    private static final Duration DEFAULT_CONNECT_TIMEOUT = Duration.ofSeconds(2);
    private static final Duration DEFAULT_READ_TIMEOUT = Duration.ofSeconds(10);

    private RemotePortSupport() {
    }

    static Duration connectTimeout() {
        return timeout("AIONN_REMOTE_RPC_CONNECT_TIMEOUT_MS",
                "aionn.remoting.connect-timeout-ms", DEFAULT_CONNECT_TIMEOUT);
    }

    static Duration readTimeout() {
        return timeout("AIONN_REMOTE_RPC_READ_TIMEOUT_MS",
                "aionn.remoting.read-timeout-ms", DEFAULT_READ_TIMEOUT);
    }

    private static Duration timeout(String envKey, String propertyKey, Duration fallback) {
        // A JVM system property takes precedence over the environment so tests/launchers can
        // override an inherited container environment deterministically.
        String raw = System.getProperty(propertyKey);
        if (raw == null || raw.isBlank()) {
            raw = System.getenv(envKey);
        }
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        try {
            long millis = Long.parseLong(raw.trim());
            return millis > 0 && millis <= Integer.MAX_VALUE ? Duration.ofMillis(millis) : fallback;
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    static List<Class<?>> portInterfaces() {
        Set<String> classNames = new LinkedHashSet<>();
        try {
            Resource[] resources = new PathMatchingResourcePatternResolver()
                    .getResources("classpath*:com/aionn/contracts/port/**/*.class");
            for (Resource resource : resources) {
                String url = resource.getURL().toString();
                int idx = url.indexOf("com/aionn/contracts/port/");
                if (idx < 0) {
                    continue;
                }
                String rel = url.substring(idx, url.length() - ".class".length());
                String className = rel.replace('/', '.');
                if (!className.contains("$")) {
                    classNames.add(className);
                }
            }
        } catch (Exception ignored) {
            // fall through with whatever was discovered
        }
        List<Class<?>> result = new ArrayList<>();
        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        if (loader == null) {
            loader = RemotePortSupport.class.getClassLoader();
        }
        for (String name : classNames) {
            try {
                Class<?> type = Class.forName(name, false, loader);
                if (type.isInterface()) {
                    result.add(type);
                }
            } catch (Throwable ignored) {
                // skip unloadable class
            }
        }
        return result;
    }

    static String domainOf(Class<?> portInterface) {
        String pkg = portInterface.getPackageName();
        String prefix = "com.aionn.contracts.port.";
        if (pkg.startsWith(prefix)) {
            String rest = pkg.substring(prefix.length());
            int dot = rest.indexOf('.');
            return dot >= 0 ? rest.substring(0, dot) : rest;
        }
        return "unknown";
    }

    static String baseUrlOf(String domain) {
        String envKey = "AIONN_REMOTE_" + domain.toUpperCase().replace('-', '_') + "_URL";
        String override = System.getenv(envKey);
        if (override == null || override.isBlank()) {
            override = System.getProperty("aionn.remoting.base-url." + domain);
        }
        if (override != null && !override.isBlank()) {
            return override.endsWith("/") ? override.substring(0, override.length() - 1) : override;
        }
        int port = DEFAULT_PORTS.getOrDefault(domain, 8080);
        return "http://aionn-" + domain + "-service:" + port;
    }
}
