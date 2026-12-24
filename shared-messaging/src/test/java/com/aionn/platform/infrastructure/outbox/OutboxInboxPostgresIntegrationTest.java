package com.aionn.platform.infrastructure.outbox;

import com.aionn.contracts.event.IntegrationEvent;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.sql.Connection;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Runs the transactional outbox and idempotent inbox repositories against a real PostgreSQL with
 * the production migration applied (row locks, SKIP LOCKED, ON CONFLICT, JSONB casts).
 */
@Testcontainers
class OutboxInboxPostgresIntegrationTest {

    private static final Instant BASE = Instant.parse("2026-12-24T10:00:00Z");

    @SuppressWarnings("resource")
    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("outbox_test")
            .withUsername("test")
            .withPassword("test");

    private DriverManagerDataSource dataSource;
    private JdbcTemplate jdbcTemplate;
    private OutboxEventStore store;
    private OutboxEventRepository repository;

    private record SampleEvent(String eventId, String orderId, Instant occurredAt, int amount)
            implements IntegrationEvent {
        @Override
        public String aggregateType() {
            return "Order";
        }

        @Override
        public String aggregateId() {
            return orderId;
        }
    }

    @BeforeEach
    void setUp() throws Exception {
        dataSource = new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        jdbcTemplate = new JdbcTemplate(dataSource);
        jdbcTemplate.execute("DROP TABLE IF EXISTS event_inbox, outbox_events, shedlock CASCADE");
        try (Connection connection = dataSource.getConnection()) {
            ScriptUtils.executeSqlScript(connection,
                    new ClassPathResource("db/migration/outbox/V11.0__transactional_outbox.sql"));
        }
        ObjectMapper mapper = new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        store = new OutboxEventStore(jdbcTemplate, mapper);
        repository = new OutboxEventRepository(jdbcTemplate, Clock.systemUTC());
    }

    private long outboxCount() {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM outbox_events", Long.class);
    }

    @Test
    void appendIsIdempotentAndRoundTripsJsonbPayload() {
        SampleEvent event = new SampleEvent("evt-1", "order-1", BASE, 120);

        store.append(event);
        store.append(event);

        assertThat(outboxCount()).isEqualTo(1);
        List<OutboxEventRecord> claimed = repository.claim(10, "worker-1", Duration.ofSeconds(60));
        assertThat(claimed).hasSize(1);
        OutboxEventRecord record = claimed.get(0);
        assertThat(record.eventId()).isEqualTo("evt-1");
        assertThat(record.eventKind()).isEqualTo("INTEGRATION");
        assertThat(record.payloadType()).isEqualTo(SampleEvent.class.getName());
        assertThat(record.payload()).contains("\"amount\": 120").contains("\"eventId\": \"evt-1\"");
        assertThat(record.aggregateType()).isEqualTo("Order");
        assertThat(record.aggregateId()).isEqualTo("order-1");
        assertThat(record.attempts()).isEqualTo(1);
    }

    @Test
    void claimRespectsPerAggregateOrderingAndPublishIsFencedByLeaseOwner() {
        store.append(new SampleEvent("evt-a1", "order-1", BASE, 1));
        store.append(new SampleEvent("evt-a2", "order-1", BASE.plusSeconds(1), 2));
        store.append(new SampleEvent("evt-b1", "order-2", BASE.plusMillis(500), 3));

        List<OutboxEventRecord> firstWave = repository.claim(10, "worker-1", Duration.ofSeconds(60));
        assertThat(firstWave).extracting(OutboxEventRecord::eventId)
                .containsExactlyInAnyOrder("evt-a1", "evt-b1");

        // A second claim while evt-a1 is still PROCESSING cannot release its successor evt-a2.
        assertThat(repository.claim(10, "worker-2", Duration.ofSeconds(60))).isEmpty();

        assertThat(repository.markPublished("evt-a1", "wrong-owner")).isFalse();
        assertThat(repository.markPublished("evt-a1", "worker-1")).isTrue();

        List<OutboxEventRecord> secondWave = repository.claim(10, "worker-2", Duration.ofSeconds(60));
        assertThat(secondWave).extracting(OutboxEventRecord::eventId).containsExactly("evt-a2");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT status FROM outbox_events WHERE event_id = 'evt-a1'", String.class))
                .isEqualTo("PUBLISHED");
    }

    @Test
    void markFailedSchedulesRetryOrDeadLettersWithBackoff() {
        store.append(new SampleEvent("evt-f1", "order-3", BASE, 10));
        OutboxEventRecord claimed = repository.claim(1, "worker-1", Duration.ofSeconds(60)).get(0);
        assertThat(claimed.eventId()).isEqualTo("evt-f1");

        Instant retryAt = BASE.plusSeconds(30);
        assertThat(repository.markFailed("evt-f1", "wrong-owner", "boom", retryAt, false)).isFalse();
        assertThat(repository.markFailed("evt-f1", "worker-1", "boom", retryAt, false)).isTrue();

        assertThat(jdbcTemplate.queryForObject(
                "SELECT status FROM outbox_events WHERE event_id = 'evt-f1'", String.class))
                .isEqualTo("PENDING");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT last_error FROM outbox_events WHERE event_id = 'evt-f1'", String.class))
                .isEqualTo("boom");
        assertThat(repository.claim(1, "worker-2", Duration.ofSeconds(60))).isEmpty();

        jdbcTemplate.update("UPDATE outbox_events SET next_attempt_at = NOW() - INTERVAL '1 second' WHERE event_id = 'evt-f1'");
        repository.claim(1, "worker-2", Duration.ofSeconds(60));
        assertThat(repository.markFailed("evt-f1", "worker-2", "dead", retryAt, true)).isTrue();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT status FROM outbox_events WHERE event_id = 'evt-f1'", String.class))
                .isEqualTo("DEAD_LETTER");
    }

    @Test
    void inboxClaimIsIdempotentPerConsumerAndRollsBackWithTransaction() {
        assertThat(repository.tryClaim("consumer-1", "evt-1")).isTrue();
        assertThat(repository.tryClaim("consumer-1", "evt-1")).isFalse();
        assertThat(repository.tryClaim("consumer-2", "evt-1")).isTrue();
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM event_inbox", Long.class))
                .isEqualTo(2);

        TransactionTemplate transaction = new TransactionTemplate(
                new DataSourceTransactionManager(dataSource));
        transaction.executeWithoutResult(status -> {
            assertThat(repository.tryClaim("consumer-1", "evt-2")).isTrue();
            status.setRollbackOnly();
        });

        // The rolled-back claim does not exist, so a redelivery can claim it again.
        assertThat(repository.tryClaim("consumer-1", "evt-2")).isTrue();
    }
}
