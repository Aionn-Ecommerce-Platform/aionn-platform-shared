package com.aionn.platform.infrastructure.remoting;

import io.opentelemetry.api.trace.propagation.W3CTraceContextPropagator;
import io.opentelemetry.context.Context;
import io.opentelemetry.context.propagation.TextMapSetter;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;

import java.io.IOException;

/**
 * Propagates the active OpenTelemetry / Micrometer trace context to internal
 * remote-port HTTP calls using the W3C traceparent header, so the target
 * service's server instrumentation continues the same trace.
 */
final class RemotePortTraceContextInterceptor implements ClientHttpRequestInterceptor {

    private static final TextMapSetter<HttpHeaders> HEADER_SETTER = (carrier, key, value) -> {
        if (carrier != null && key != null && value != null) {
            carrier.set(key, value);
        }
    };

    @Override
    public ClientHttpResponse intercept(
            HttpRequest request,
            byte[] body,
            ClientHttpRequestExecution execution) throws IOException {
        W3CTraceContextPropagator.getInstance()
                .inject(Context.current(), request.getHeaders(), HEADER_SETTER);
        return execution.execute(request, body);
    }
}
