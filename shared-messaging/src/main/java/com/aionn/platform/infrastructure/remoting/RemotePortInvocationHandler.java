package com.aionn.platform.infrastructure.remoting;

import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Type;
import java.util.Optional;

class RemotePortInvocationHandler implements InvocationHandler {

    private final Class<?> portInterface;
    private final RestClient client;
    private final String baseUrl;
    private final String domain;

    RemotePortInvocationHandler(Class<?> portInterface, RestClient client) {
        this.portInterface = portInterface;
        this.client = client;
        this.domain = RemotePortSupport.domainOf(portInterface);
        this.baseUrl = RemotePortSupport.baseUrlOf(domain);
    }

    @Override
    public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
        if (method.getDeclaringClass() == Object.class) {
            return switch (method.getName()) {
                case "toString" -> "RemotePortProxy[" + portInterface.getName() + "]";
                case "hashCode" -> System.identityHashCode(proxy);
                case "equals" -> proxy == args[0];
                default -> null;
            };
        }

        String path = baseUrl + "/internal/rpc/" + domain + "/"
                + portInterface.getSimpleName() + "/" + method.getName();
        String requestJson;
        try {
            Object[] safeArgs = args == null ? new Object[0] : args;
            requestJson = RemotePortSupport.MAPPER.writeValueAsString(safeArgs);
        } catch (Exception ex) {
            throw new IllegalStateException("Unable to serialize remote port call " + method, ex);
        }

        String responseJson;
        try {
            responseJson = client.post()
                    .uri(path)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(requestJson)
                    .retrieve()
                    .body(String.class);
        } catch (RestClientResponseException ex) {
            throw translateError(method, ex.getResponseBodyAsString(), ex);
        } catch (RestClientException ex) {
            throw new RemotePortException("Remote port call failed for " + domain + "#"
                    + portInterface.getSimpleName() + "." + method.getName() + ": " + ex.getMessage(), ex);
        }

        Class<?> returnType = method.getReturnType();
        if (returnType == void.class) {
            return null;
        }
        if (responseJson == null || responseJson.isBlank()) {
            return defaultReturn(returnType);
        }
        JsonNode node = RemotePortSupport.MAPPER.readTree(responseJson);
        if (node == null || node.isNull()) {
            return defaultReturn(returnType);
        }
        Type genericType = method.getGenericReturnType();
        JavaType javaType = RemotePortSupport.MAPPER.getTypeFactory().constructType(genericType);
        return RemotePortSupport.MAPPER.convertValue(node, javaType);
    }

    private static Object defaultReturn(Class<?> returnType) {
        if (Optional.class.isAssignableFrom(returnType)) {
            return Optional.empty();
        }
        if (returnType == boolean.class) {
            return false;
        }
        if (returnType == int.class || returnType == Integer.class) {
            return 0;
        }
        if (returnType == long.class || returnType == Long.class) {
            return 0L;
        }
        if (returnType == double.class || returnType == Double.class) {
            return 0d;
        }
        return null;
    }

    private static RuntimeException translateError(Method method, String body, RestClientResponseException http) {
        String errorType = null;
        String message = http.getStatusText();
        try {
            JsonNode node = RemotePortSupport.MAPPER.readTree(body == null ? "" : body);
            if (node != null && node.has("errorType")) {
                errorType = node.get("errorType").asText();
            }
            if (node != null && node.has("message")) {
                message = node.get("message").asText();
            }
        } catch (Exception ignored) {
            // fall back to status text
        }
        try {
            if (errorType != null) {
                Class<?> exClass = Class.forName(errorType, false, Thread.currentThread().getContextClassLoader());
                try {
                    var ctor = exClass.getConstructor(String.class);
                    Throwable ex = (Throwable) ctor.newInstance(message);
                    return new RemotePortException(method.getName() + " failed: " + message, ex);
                } catch (NoSuchMethodException ignored) {
                    // try a few common constructor shapes below
                }
            }
        } catch (Throwable ignored) {
            // fall through
        }
        return new RemotePortException(method.getName() + " remote call failed ("
                + (errorType == null ? "unknown" : errorType) + "): " + message, http);
    }
}
