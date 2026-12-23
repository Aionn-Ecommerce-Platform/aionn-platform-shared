package com.aionn.platform.infrastructure.outbox;

import com.aionn.contracts.event.IntegrationEvent;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Consumes integration events from all domain topics and re-publishes them as
 * Spring application events so existing module {@code @EventListener} methods
 * (and the transactional inbox aspect) work unchanged across services.
 *
 * <p>Failures are never swallowed: unprocessable records raise {@link PoisonEventException}
 * (sent straight to {@code <topic>.DLT}) and listener failures propagate to the container
 * error handler, which retries with backoff and then dead-letters the record.
 */
@Component
@ConditionalOnProperty(name = "spring.kafka.bootstrap-servers")
public class KafkaIntegrationEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(KafkaIntegrationEventConsumer.class);
    private static final String EVENT_TYPE_PREFIX = "com.aionn.contracts.event.";

    private final ApplicationEventPublisher eventPublisher;
    private final ObjectMapper objectMapper;

    public KafkaIntegrationEventConsumer(ApplicationEventPublisher eventPublisher,
                                         ObjectMapper objectMapper) {
        this.eventPublisher = eventPublisher;
        this.objectMapper = objectMapper;
    }

    @KafkaListener(
            id = "aionnIntegrationEventListener",
            groupId = "${spring.application.name:aionn-service}",
            topics = {
                    "aionn.identity.identity-events.v1",
                    "aionn.catalog.catalog-events.v1",
                    "aionn.inventory.inventory-events.v1",
                    "aionn.ordering.ordering-events.v1",
                    "aionn.payment.payment-events.v1",
                    "aionn.shipping.shipping-events.v1",
                    "aionn.promotion.promotion-events.v1",
                    "aionn.notification.notification-events.v1",
                    "aionn.recommendation.interaction-events.v1",
                    "aionn.chat.chat-events.v1"
            })
    public void onMessage(String message) {
        if (message == null || message.isBlank()) {
            throw new PoisonEventException("Empty Kafka message");
        }
        JsonNode root;
        try {
            root = objectMapper.readTree(message);
        } catch (JsonProcessingException ex) {
            throw new PoisonEventException("Kafka message is not valid JSON: " + ex.getOriginalMessage(), ex);
        }
        String eventType = root.path("eventType").asText("");
        if (!eventType.startsWith(EVENT_TYPE_PREFIX)) {
            throw new PoisonEventException("Disallowed eventType: " + eventType);
        }
        Class<?> payloadClass;
        try {
            payloadClass = Class.forName(eventType);
        } catch (ClassNotFoundException ex) {
            throw new PoisonEventException("Unknown eventType: " + eventType, ex);
        }
        if (!IntegrationEvent.class.isAssignableFrom(payloadClass)) {
            throw new PoisonEventException("Payload class is not an IntegrationEvent: " + eventType);
        }
        JsonNode payloadNode = root.get("payload");
        if (payloadNode == null || payloadNode.isNull()) {
            throw new PoisonEventException("Kafka message has no payload: " + eventType);
        }
        Object payload;
        try {
            payload = objectMapper.treeToValue(payloadNode, payloadClass);
        } catch (JsonProcessingException | IllegalArgumentException ex) {
            throw new PoisonEventException("Payload does not match " + eventType + ": " + ex.getMessage(), ex);
        }
        // Listener exceptions intentionally propagate to the container error handler (retry, then DLT).
        eventPublisher.publishEvent(payload);
        log.debug("Consumed integration event {} ({})", eventType, root.path("eventId").asText(""));
    }
}
