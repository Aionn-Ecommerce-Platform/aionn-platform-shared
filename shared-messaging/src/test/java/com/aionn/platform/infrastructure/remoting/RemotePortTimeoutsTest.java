package com.aionn.platform.infrastructure.remoting;

import com.aionn.contracts.port.identity.UserProfileLookupPort;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RemotePortTimeoutsTest {

    private static final String BASE_URL_PROPERTY = "aionn.remoting.base-url.identity";
    private static final String CONNECT_PROPERTY = "aionn.remoting.connect-timeout-ms";
    private static final String READ_PROPERTY = "aionn.remoting.read-timeout-ms";

    private HttpServer server;
    private String previousBaseUrl;
    private String previousConnect;
    private String previousRead;

    @BeforeEach
    void snapshotProperties() {
        previousBaseUrl = System.getProperty(BASE_URL_PROPERTY);
        previousConnect = System.getProperty(CONNECT_PROPERTY);
        previousRead = System.getProperty(READ_PROPERTY);
    }

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.stop(0);
        }
        restore(BASE_URL_PROPERTY, previousBaseUrl);
        restore(CONNECT_PROPERTY, previousConnect);
        restore(READ_PROPERTY, previousRead);
    }

    private static void restore(String key, String value) {
        if (value == null) {
            System.clearProperty(key);
        } else {
            System.setProperty(key, value);
        }
    }

    private void startServer(boolean slow) throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/internal/rpc/identity/UserProfileLookupPort/findProfiles", exchange -> {
            drain(exchange);
            if (slow) {
                sleep(800);
            }
            respond(exchange, 200, "{\"u1\":{\"userId\":\"u1\",\"username\":\"alice\","
                    + "\"displayName\":\"Alice\",\"avatarUrl\":null}}");
        });
        server.start();
        System.setProperty(BASE_URL_PROPERTY,
                "http://127.0.0.1:" + server.getAddress().getPort());
    }

    private UserProfileLookupPort proxy() {
        RemotePortProxyFactoryBean factory = new RemotePortProxyFactoryBean();
        factory.setPortInterface(UserProfileLookupPort.class);
        return (UserProfileLookupPort) factory.getObject();
    }

    @Test
    void remoteCallSucceedsWithConfiguredTimeouts() throws IOException {
        startServer(false);
        System.setProperty(CONNECT_PROPERTY, "500");
        System.setProperty(READ_PROPERTY, "1500");

        UserProfileLookupPort.UserProfile profile = proxy().findProfiles(Set.of("u1")).get("u1");

        assertThat(profile.username()).isEqualTo("alice");
        assertThat(profile.displayName()).isEqualTo("Alice");
    }

    @Test
    void slowRemoteCallFailsWithRemotePortExceptionWhenReadTimeoutExceeded() throws IOException {
        startServer(true);
        System.setProperty(CONNECT_PROPERTY, "500");
        System.setProperty(READ_PROPERTY, "120");

        long start = System.nanoTime();
        assertThatThrownBy(() -> proxy().findProfiles(Set.of("u1")))
                .isInstanceOf(RemotePortException.class)
                .hasMessageContaining("Remote port call failed for identity#UserProfileLookupPort.findProfiles");

        Duration elapsed = Duration.ofNanos(System.nanoTime() - start);
        assertThat(elapsed).isLessThan(Duration.ofMillis(700));
    }

    @Test
    void invalidOrMissingTimeoutPropertiesFallBackToDefaults() {
        System.clearProperty(CONNECT_PROPERTY);
        System.clearProperty(READ_PROPERTY);
        System.setProperty(CONNECT_PROPERTY, "not-a-number");
        System.setProperty(READ_PROPERTY, "0");

        assertThat(RemotePortSupport.connectTimeout()).isEqualTo(Duration.ofSeconds(2));
        assertThat(RemotePortSupport.readTimeout()).isEqualTo(Duration.ofSeconds(10));

        System.setProperty(CONNECT_PROPERTY, "750");
        System.setProperty(READ_PROPERTY, "4500");
        assertThat(RemotePortSupport.connectTimeout()).isEqualTo(Duration.ofMillis(750));
        assertThat(RemotePortSupport.readTimeout()).isEqualTo(Duration.ofMillis(4500));

        // Values beyond Integer.MAX_VALUE milliseconds are rejected instead of overflowing.
        System.setProperty(CONNECT_PROPERTY, "3000000000");
        System.setProperty(READ_PROPERTY, "3000000000");
        assertThat(RemotePortSupport.connectTimeout()).isEqualTo(Duration.ofSeconds(2));
        assertThat(RemotePortSupport.readTimeout()).isEqualTo(Duration.ofSeconds(10));
    }

    private static void drain(HttpExchange exchange) throws IOException {
        exchange.getRequestBody().readAllBytes();
    }

    private static void respond(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }
}
