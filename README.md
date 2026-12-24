# Aionn Platform Shared

Reusable shared libraries for the Aionn microservices, published as `com.aionn.platform:*` artifacts (current version `0.1.11` in the root Gradle build). The modules provide technical and cross-cutting building blocks only: domain primitives, web/security infrastructure, caching, messaging and outbox support, observability helpers, and test utilities. Business rules stay in each individual service.

## Modules

| Module | What it provides |
| --- | --- |
| `shared-kernel` | Base domain/application primitives: `BaseId`, `Entity`, `AggregateRoot`, `DomainEvent`, `EventEnvelope`, value objects (`Money`, `PhoneNumber`, `OffsetPagination`, `SortDirection`), `Guard`, domain exceptions, command/query use-case interfaces, `EventPublisher`/`RateLimiterPort` ports, and utilities (ID/OTP generation, SHA-256 hashing, slug/IP validation, retry backoff, minor-unit money conversion). |
| `shared-web` | Spring Web infrastructure: `ApiResponse`/`PageMetadata`, global exception handlers, client IP resolution, API versioning (`@ApiVersion`), idempotency support (`@IdempotentRequest`, Redis store, body-caching filter, response replay advice), locale/i18n interceptor and properties, Jackson configuration, JSON validation, and Cloudinary credentials/upload signing configuration. |
| `shared-security-web` | Gateway identity integration and abuse controls: `IdentityHeaders` and `HeaderAuthenticationFilter` (consume gateway-relayed identity headers), Redis-backed IP rate limiter and IP blacklist filter, security properties, and configuration. |
| `shared-cache` | Two-tier Caffeine + Redis cache abstraction (`TwoTierCache`, factory, registry, settings), cache invalidation publisher/listener over Redis, and a Redis rate limiter. |
| `shared-messaging` | Integration events and cross-module ports for catalog, identity, inventory, ordering, payment, promotion, shipping, chat, and notification; Kafka publisher/consumer configuration and topic constants; transactional outbox (record/repository/store, dispatcher, scheduler, leasing, dead-letter handling and metrics, inbox aspect), Spring event publishers, ShedLock distributed scheduling configuration, remote-port client/proxy support with trace-context propagation and connect/read timeouts, and a Flyway migration for `outbox_events`, `event_inbox`, and `shedlock`. |
| `shared-observability` | Request ID filter, metrics properties, and service tag helpers for Micrometer/OpenTelemetry. |
| `shared-test` | Shared test helpers (`SmokeAssertions`). |
| `platform-bom` | Gradle Java Platform BOM (`aionn-platform-bom`) aligning all `shared-*` modules with Spring Boot `4.1.2`, Spring Cloud `2025.1.2`, gRPC `1.68.1`, Resilience4j `2.4.0`, MapStruct `1.6.3`, and Testcontainers `1.21.4`. |

## How services use it

Services depend on the published modules from GitHub Packages (or `mavenLocal()` for local testing), for example:

```groovy
implementation 'com.aionn.platform:shared-kernel:0.1.11'
implementation 'com.aionn.platform:shared-web:0.1.11'
implementation 'com.aionn.platform:shared-security-web:0.1.11'
implementation 'com.aionn.platform:shared-cache:0.1.11'
implementation 'com.aionn.platform:shared-messaging:0.1.11'
implementation 'com.aionn.platform:shared-observability:0.1.11'
```

Consumers may instead import the BOM `com.aionn.platform:aionn-platform-bom:0.1.11`. Each service pins its shared-module version explicitly and upgrades when the new version is published; configuration is supplied through each service's Spring properties (for example `aionn.web`, `security.idempotency`, `aionn.outbox`, `aionn.shared.cache.two-tier`, `security.ip`, `metrics`, `cloudinary`).

## Remote-port HTTP RPC timeouts

Internal HTTP RPC proxies (`/internal/rpc/**`, `RemotePortProxyFactoryBean`) use a JDK `HttpClient` with configurable connect/read timeouts:

| Environment variable | JVM system property | Default |
| --- | --- | --- |
| `AIONN_REMOTE_RPC_CONNECT_TIMEOUT_MS` | `aionn.remoting.connect-timeout-ms` | `2000` ms |
| `AIONN_REMOTE_RPC_READ_TIMEOUT_MS` | `aionn.remoting.read-timeout-ms` | `10000` ms |

A system property takes precedence over the environment variable; invalid, non-positive or `> Integer.MAX_VALUE` millisecond values fall back to the default. Timeout/transport failures are wrapped in `RemotePortException` with the domain, port and method name.

## Build and test

Requires Java 21.

```bash
./gradlew build
./gradlew :shared-kernel:test
./gradlew :platform-bom:generatePomFileForMavenBomPublication
```

CI runs `shared-build-test` (`./gradlew clean build --no-daemon`) and `bom-validate` (BOM POM generation).

## Publishing

Publish all modules and the BOM to GitHub Packages with the `Publish Shared Packages` workflow (manual dispatch), or locally:

```bash
export GITHUB_ACTOR=<github-user>
export GITHUB_TOKEN=<token-with-packages-write>
./gradlew publish --no-daemon
```

For local development without publishing:

```bash
./gradlew publishToMavenLocal
```

The Maven repository is `https://maven.pkg.github.com/aionn-ecommerce-platform/aionn-platform-shared`. Bump the root `version` in `build.gradle` before publishing changes that services should consume.
