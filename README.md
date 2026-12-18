# aionn-platform-shared

Multi-module shared runtime cho Aionn microservices (tÃ¡ch tá»« \shared:kernel\ + \shared:infrastructure\ + \shared:bom\ cá»§a modulith). KhÃ´ng chá»©a business logic/domain cá»§a service.

## Modules
- \shared-kernel\: primitives thuáº§n Java (\Money\, \Guard\, \EventEnvelope\... vá» sau).
- \shared-web\: \ApiResponse\, \PageMetadata\, exception handler, idempotency web filter (chá»‰ service Spring MVC).
- \shared-security-web\: filter Ä‘á»c \X-User-Id\/\X-User-Roles\ downstream.
- \shared-cache\: cache keys/Redis two-tier cache tiá»‡n Ã­ch.
- \shared-messaging\: Kafka publisher/consumer + transactional outbox/inbox.
- \shared-observability\: log JSON/trace/metric helper.
- \shared-test\: testFixtures/Testcontainers/ArchUnit helpers (test only).
- \platform-bom\: \com.aionn:aionn-platform-bom\ â€” chá»‰ dependencyManagement (Spring Boot/Cloud/gRPC/Resilience4j/MapStruct).

## Tráº¡ng thÃ¡i
- Skeleton Phase 1: má»—i module cÃ³ class + unit test tá»‘i thiá»ƒu; outbox/inbox, web/security/cache/messaging tháº­t sáº½ Ä‘Æ°á»£c port tá»« modulith.
- KhÃ´ng dÃ¹ng cho gateway WebFlux/discovery náº¿u kÃ©o servlet/JPA (ArchUnit rule sáº½ bá»• sung).

## Cháº¡y local
`ash
./gradlew build
`

## CI
- \shared-build-test\: \./gradlew clean build\
- \om-validate\: \./gradlew :platform-bom:generatePomFileForMavenBomPublication\
- KhÃ´ng cÃ³ CD/deploy; publish artifact thá»§ cÃ´ng qua \workflow_dispatch\ khi cáº§n.