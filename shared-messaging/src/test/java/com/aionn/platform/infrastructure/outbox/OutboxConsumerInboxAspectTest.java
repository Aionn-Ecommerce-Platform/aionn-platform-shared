package com.aionn.platform.infrastructure.outbox;

import com.aionn.contracts.event.ordering.OrderPlacedIntegrationEvent;
import org.junit.jupiter.api.Test;
import org.springframework.aop.aspectj.annotation.AspectJProxyFactory;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OutboxConsumerInboxAspectTest {

    private final InMemoryInboxRepository repository = new InMemoryInboxRepository();
    private final StubTransactionManager transactionManager = new StubTransactionManager();

    private <T> T instrument(T target) {
        AspectJProxyFactory factory = new AspectJProxyFactory(target);
        factory.addAspect(new OutboxConsumerInboxAspect(repository, transactionManager));
        return factory.getProxy();
    }

    private static OrderPlacedIntegrationEvent event(String eventId) {
        return new OrderPlacedIntegrationEvent(eventId, "order-1", "user-1", "m-1", "prop-1",
                List.of(), BigDecimal.TEN, "VND", null, "COD", null);
    }

    static class TestListener {
        int calls;
        boolean fail;

        @EventListener
        public void onOrderPlaced(OrderPlacedIntegrationEvent event) {
            calls++;
            if (fail) {
                throw new IllegalStateException("handler failed");
            }
        }
    }

    @Test
    void firstDeliveryClaimsTheInboxAndRunsTheListener() {
        TestListener target = new TestListener();
        TestListener listener = instrument(target);

        listener.onOrderPlaced(event("evt-1"));

        assertThat(target.calls).isEqualTo(1);
        assertThat(repository.claimed).hasSize(1);
        assertThat(transactionManager.rollbacks).isZero();
    }

    @Test
    void redeliveredEventIsSkippedBecauseTheInboxClaimConflicts() {
        TestListener target = new TestListener();
        TestListener listener = instrument(target);

        listener.onOrderPlaced(event("evt-1"));
        listener.onOrderPlaced(event("evt-1"));
        listener.onOrderPlaced(event("evt-2"));

        assertThat(target.calls).isEqualTo(2);
        assertThat(repository.claimed).hasSize(2);
    }

    @Test
    void listenerFailurePropagatesAndRollsBackTheClaimSoTheEventCanBeRetried() {
        TestListener raw = new TestListener();
        raw.fail = true;
        TestListener listener = instrument(raw);

        assertThatThrownBy(() -> listener.onOrderPlaced(event("evt-1")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("handler failed");

        assertThat(raw.calls).isEqualTo(1);
        assertThat(transactionManager.rollbacks).isEqualTo(1);
    }

    /** Simulates the PostgreSQL unique index on (consumer_id, event_id) with ON CONFLICT DO NOTHING. */
    static class InMemoryInboxRepository extends OutboxEventRepository {
        final Set<String> claimed = new HashSet<>();

        InMemoryInboxRepository() {
            super(new JdbcTemplate(), Clock.systemUTC());
        }

        @Override
        boolean tryClaim(String consumerId, String eventId) {
            return claimed.add(consumerId + "|" + eventId);
        }
    }

    static class StubTransactionManager extends AbstractPlatformTransactionManager {
        int rollbacks;

        @Override
        protected Object doGetTransaction() {
            return new Object();
        }

        @Override
        protected void doBegin(Object transaction, TransactionDefinition definition) {
        }

        @Override
        protected void doCommit(DefaultTransactionStatus status) {
        }

        @Override
        protected void doRollback(DefaultTransactionStatus status) {
            rollbacks++;
        }
    }
}
