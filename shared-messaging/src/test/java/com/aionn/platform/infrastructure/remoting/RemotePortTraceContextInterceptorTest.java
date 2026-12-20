package com.aionn.platform.infrastructure.remoting;

import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.SpanContext;
import io.opentelemetry.api.trace.TraceFlags;
import io.opentelemetry.api.trace.TraceState;
import io.opentelemetry.context.Context;
import io.opentelemetry.context.Scope;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpRequest;

import java.net.URI;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class RemotePortTraceContextInterceptorTest {

    private static final String TRACE_ID = "0123456789abcdef0123456789abcdef";
    private static final String SPAN_ID = "0123456789abcdef";

    @Test
    void injectsW3cTraceparentFromCurrentSpan() throws Exception {
        SpanContext spanContext = SpanContext.create(
                TRACE_ID, SPAN_ID, TraceFlags.getSampled(), TraceState.getDefault());
        Span span = Span.wrap(spanContext);
        HttpHeaders headers = new HttpHeaders();
        HttpRequest request = new HttpRequest() {
            @Override
            public HttpMethod getMethod() {
                return HttpMethod.POST;
            }

            @Override
            public URI getURI() {
                return URI.create("http://aionn-catalog-service:8082/internal/rpc/catalog/CatalogQueryPort/search");
            }

            @Override
            public HttpHeaders getHeaders() {
                return headers;
            }

            @Override
            public Map<String, Object> getAttributes() {
                return Map.of();
            }
        };

        RemotePortTraceContextInterceptor interceptor = new RemotePortTraceContextInterceptor();
        try (Scope ignored = Context.root().with(span).makeCurrent()) {
            interceptor.intercept(request, new byte[0], (req, body) -> null);
        }

        assertThat(headers.getFirst("traceparent"))
                .isEqualTo("00-" + TRACE_ID + "-" + SPAN_ID + "-01");
    }

    @Test
    void doesNotInjectTraceparentWithoutActiveSpan() throws Exception {
        HttpHeaders headers = new HttpHeaders();
        HttpRequest request = new HttpRequest() {
            @Override
            public HttpMethod getMethod() {
                return HttpMethod.POST;
            }

            @Override
            public URI getURI() {
                return URI.create("http://aionn-catalog-service:8082/internal/rpc/catalog/CatalogQueryPort/search");
            }

            @Override
            public HttpHeaders getHeaders() {
                return headers;
            }

            @Override
            public Map<String, Object> getAttributes() {
                return Map.of();
            }
        };

        RemotePortTraceContextInterceptor interceptor = new RemotePortTraceContextInterceptor();
        try (Scope ignored = Context.root().makeCurrent()) {
            interceptor.intercept(request, new byte[0], (req, body) -> null);
        }

        assertThat(headers.getFirst("traceparent")).isNull();
    }
}
