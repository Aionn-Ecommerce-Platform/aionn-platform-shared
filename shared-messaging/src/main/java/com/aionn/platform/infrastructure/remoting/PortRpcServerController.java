package com.aionn.platform.infrastructure.remoting;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.context.ApplicationContext;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * Internal RPC endpoint for cross-service contracts ports. Only reachable on
 * the internal Docker network; the gateway blocks /internal/** from outside.
 */
@RestController
public class PortRpcServerController {

    private final ApplicationContext applicationContext;
    private final ObjectMapper mapper = RemotePortSupport.MAPPER;

    public PortRpcServerController(ApplicationContext applicationContext) {
        this.applicationContext = applicationContext;
    }

    @PostMapping(value = "/internal/rpc/{domain}/{port}/{method}", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<String> invoke(@PathVariable String domain,
                                         @PathVariable String port,
                                         @PathVariable String method,
                                         @RequestBody(required = false) String body) {
        try {
            Class<?> iface = Class.forName("com.aionn.contracts.port." + domain + "." + port);
            Object bean = resolveBean(iface);
            JsonNode argsNode = (body == null || body.isBlank()) ? mapper.createArrayNode() : mapper.readTree(body);
            if (argsNode == null || !argsNode.isArray()) {
                return error(HttpStatus.BAD_REQUEST, "IllegalArgumentException",
                        "RPC arguments must be a JSON array");
            }
            List<Method> candidates = new ArrayList<>();
            for (Method candidate : iface.getMethods()) {
                if (candidate.getName().equals(method) && candidate.getParameterCount() == argsNode.size()
                        && !candidate.isSynthetic()) {
                    candidates.add(candidate);
                }
            }
            if (candidates.isEmpty()) {
                return error(HttpStatus.NOT_FOUND, "NoSuchMethodException",
                        "No port method " + port + "#" + method + " with " + argsNode.size() + " args");
            }

            Object lastArgError = null;
            for (Method candidate : candidates) {
                Object[] args;
                try {
                    args = convertArgs(candidate, argsNode);
                } catch (Exception ex) {
                    lastArgError = ex;
                    continue;
                }
                try {
                    Object result = candidate.invoke(bean, args);
                    return ResponseEntity.ok()
                            .contentType(MediaType.APPLICATION_JSON)
                            .body(mapper.writeValueAsString(result));
                } catch (InvocationTargetException ex) {
                    Throwable cause = ex.getCause() == null ? ex : ex.getCause();
                    return error(HttpStatus.INTERNAL_SERVER_ERROR, cause.getClass().getName(),
                            String.valueOf(cause.getMessage()));
                } catch (IllegalArgumentException ex) {
                    lastArgError = ex;
                }
            }
            return error(HttpStatus.BAD_REQUEST, "IllegalArgumentException",
                    "Unable to bind RPC arguments for " + port + "#" + method + ": " + lastArgError);
        } catch (Throwable ex) {
            return error(HttpStatus.INTERNAL_SERVER_ERROR, ex.getClass().getName(),
                    String.valueOf(ex.getMessage()));
        }
    }

    private Object resolveBean(Class<?> iface) {
        try {
            return applicationContext.getBean(iface);
        } catch (org.springframework.beans.factory.NoUniqueBeanDefinitionException ex) {
            Map<String, ?> beans = applicationContext.getBeansOfType(iface);
            if (!beans.isEmpty()) {
                return beans.values().iterator().next();
            }
            throw ex;
        }
    }

    private Object[] convertArgs(Method method, JsonNode argsNode) {
        Class<?>[] types = method.getParameterTypes();
        Object[] args = new Object[types.length];
        for (int i = 0; i < types.length; i++) {
            var javaType = mapper.getTypeFactory().constructType(method.getGenericParameterTypes()[i]);
            JsonNode node = argsNode.get(i);
            args[i] = node == null ? null : mapper.convertValue(node, javaType);
        }
        return args;
    }

    private ResponseEntity<String> error(HttpStatus status, String errorType, String message) {
        ObjectNode node = mapper.createObjectNode();
        node.put("errorType", errorType);
        node.put("message", message == null ? "" : message);
        try {
            return ResponseEntity.status(status)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(mapper.writeValueAsString(node));
        } catch (Exception ex) {
            return ResponseEntity.status(status).contentType(MediaType.APPLICATION_JSON)
                    .body("{\"errorType\":\"RpcError\",\"message\":\"serialization failed\"}");
        }
    }
}
