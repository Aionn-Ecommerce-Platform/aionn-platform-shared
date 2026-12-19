package com.aionn.platform.infrastructure.outbox;

/** Resolves the per-domain Kafka topic for an integration event payload class. */
final class KafkaTopics {

    static final String[] ALL_TOPICS = {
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
    };

    private KafkaTopics() {
    }

    static String topicFor(String payloadType) {
        if (payloadType == null) {
            throw new IllegalArgumentException("payloadType is required");
        }
        String prefix = "com.aionn.contracts.event.";
        if (!payloadType.startsWith(prefix)) {
            throw new IllegalArgumentException("Unsupported integration event payload type: " + payloadType);
        }
        String rest = payloadType.substring(prefix.length());
        int dot = rest.indexOf('.');
        String domain = dot >= 0 ? rest.substring(0, dot) : rest;
        return switch (domain) {
            case "identity" -> "aionn.identity.identity-events.v1";
            case "catalog" -> "aionn.catalog.catalog-events.v1";
            case "inventory" -> "aionn.inventory.inventory-events.v1";
            case "ordering" -> "aionn.ordering.ordering-events.v1";
            case "payment" -> "aionn.payment.payment-events.v1";
            case "shipping" -> "aionn.shipping.shipping-events.v1";
            case "promotion" -> "aionn.promotion.promotion-events.v1";
            case "notification" -> "aionn.notification.notification-events.v1";
            case "recommendation" -> "aionn.recommendation.interaction-events.v1";
            case "chat" -> "aionn.chat.chat-events.v1";
            default -> throw new IllegalArgumentException("No Kafka topic for event domain: " + domain);
        };
    }
}
