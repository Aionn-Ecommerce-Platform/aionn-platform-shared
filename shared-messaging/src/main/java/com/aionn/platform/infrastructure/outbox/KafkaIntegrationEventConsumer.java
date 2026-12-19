package com.aionn.platform.infrastructure.outbox;

import com.aionn.contracts.event.IntegrationEvent;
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
 */
@Component
@ConditionalOnProperty(name = "spring.kafka.bootstrap-servers")
public class KafkaIntegrationEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(KafkaIntegrationEventConsumer.class);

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
            return;
        }
        try {
            JsonNode root = objectMapper.readTree(message);
            String eventType = root.path("eventType").asText("");
            if (!eventType.startsWith("com.aionn.contracts.event.")) {
                log.warn("Ignoring Kafka message with disallowed eventType: {}", eventType);
                return;
            }
            Class<?> payloadClass = Class.forName(eventType);
            if (!IntegrationEvent.class.isAssignableFrom(payloadClass)) {
                log.warn("Ignoring Kafka message whose payload is not an IntegrationEvent: {}", eventType);
                return;
            }
            JsonNode payloadNode = root.get("payload");
            if (payloadNode == null || payloadNode.isNull()) {
                return;
            }
            Object payload = objectMapper.treeToValue(payloadNode, payloadClass);
            eventPublisher.publishEvent(payload);
            log.debug("Consumed integration event {} ({})", eventType, root.path("eventId").asText(""));
        } catch (Exception ex) {
            log.error("Failed to consume Kafka integration event: {}", ex.getMessage(), ex);
        }
    }
}
