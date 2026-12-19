package com.aionn.platform.infrastructure.remoting;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jdk8.Jdk8Module;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

final class RemotePortSupport {

    static final ObjectMapper MAPPER = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .registerModule(new Jdk8Module())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);

    private RemotePortSupport() {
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

    static String serviceNameOf(Class<?> portInterface) {
        return "aionn-" + domainOf(portInterface) + "-service";
    }
}
