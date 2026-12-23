package com.aionn.platform.infrastructure.outbox;

import com.aionn.contracts.event.ordering.OrderPlacedIntegrationEvent;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class KafkaIntegrationEventConsumerTest {

    private static final String EVENT_CLASS =
            "com.aionn.contracts.event.ordering.OrderPlacedIntegrationEvent";

    private final ObjectMapper objectMapper = JsonMapper.builder().findAndAddModules().build();
    private final List<Object> published = new ArrayList<>();
    private final KafkaIntegrationEventConsumer consumer =
            new KafkaIntegrationEventConsumer(published::add, objectMapper);

    private static String validMessage() {
        return """
                {
                  "eventId": "evt-1",
                  "eventType": "%s",
                  "payload": {
                    "eventId": "evt-1",
                    "orderId": "order-1",
                    "userId": "user-1",
                    "merchantId": "m-1",
                    "proposalId": "prop-1",
                    "items": [{"skuId": "sku-1", "quantity": 1, "unitPrice": 100,
                               "warehouseId": "wh-1", "reservationId": "res-1"}],
                    "totalAmount": 100,
                    "currency": "VND",
                    "addressId": null,
                    "paymentMethodId": "COD",
                    "occurredAt": "2026-01-01T00:00:00Z"
                  }
                }
                """.formatted(EVENT_CLASS);
    }

    @Test
    void publishesValidIntegrationEvent() {
        consumer.onMessage(validMessage());

        assertThat(published).hasSize(1);
        assertThat(published.getFirst()).isInstanceOf(OrderPlacedIntegrationEvent.class);
        assertThat(((OrderPlacedIntegrationEvent) published.getFirst()).orderId()).isEqualTo("order-1");
    }

    @Test
    void malformedJsonIsPoison() {
        assertThatThrownBy(() -> consumer.onMessage("{not-json"))
                .isInstanceOf(PoisonEventException.class);
        assertThat(published).isEmpty();
    }

    @Test
    void disallowedEventTypeIsPoison() {
        String message = "{\"eventType\":\"java.lang.RuntimeException\",\"payload\":{}}";
        assertThatThrownBy(() -> consumer.onMessage(message))
                .isInstanceOf(PoisonEventException.class);
        assertThat(published).isEmpty();
    }

    @Test
    void unknownEventClassIsPoison() {
        String message = "{\"eventType\":\"com.aionn.contracts.event.ordering.DoesNotExist\",\"payload\":{}}";
        assertThatThrownBy(() -> consumer.onMessage(message))
                .isInstanceOf(PoisonEventException.class);
    }

    @Test
    void missingPayloadIsPoison() {
        String message = "{\"eventType\":\"" + EVENT_CLASS + "\"}";
        assertThatThrownBy(() -> consumer.onMessage(message))
                .isInstanceOf(PoisonEventException.class);
        assertThat(published).isEmpty();
    }

    @Test
    void payloadNotMatchingEventClassIsPoison() {
        String message = "{\"eventType\":\"" + EVENT_CLASS + "\",\"payload\":{\"orderId\":\"order-1\"}}";
        assertThatThrownBy(() -> consumer.onMessage(message))
                .isInstanceOf(PoisonEventException.class);
        assertThat(published).isEmpty();
    }

    @Test
    void listenerFailurePropagatesSoTheContainerCanRetryAndDeadLetter() {
        KafkaIntegrationEventConsumer failing = new KafkaIntegrationEventConsumer(event -> {
            throw new IllegalStateException("database unavailable");
        }, objectMapper);

        assertThatThrownBy(() -> failing.onMessage(validMessage()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("database unavailable");
    }
}
