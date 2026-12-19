package com.aionn.platform.infrastructure.outbox;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

/** Publishes outbox integration events to Kafka; enabled when spring.kafka.bootstrap-servers is set. */
@Component
@ConditionalOnProperty(name = "spring.kafka.bootstrap-servers")
public class KafkaOutboxPublisher {

    private static final Logger log = LoggerFactory.getLogger(KafkaOutboxPublisher.class);

    private final ObjectProvider<KafkaTemplate<String, String>> kafkaTemplateProvider;
    private final ObjectMapper objectMapper;

    public KafkaOutboxPublisher(ObjectProvider<KafkaTemplate<String, String>> kafkaTemplateProvider,
                                ObjectMapper objectMapper) {
        this.kafkaTemplateProvider = kafkaTemplateProvider;
        this.objectMapper = objectMapper;
    }

    public void publish(OutboxEventRecord record, Object payload) {
        KafkaTemplate<String, String> template = kafkaTemplateProvider.getIfAvailable();
        if (template == null) {
            throw new IllegalStateException("KafkaTemplate is not available");
        }
        String topic = KafkaTopics.topicFor(record.payloadType());
        String key = record.aggregateId() != null && !record.aggregateId().isBlank()
                ? record.aggregateId() : record.eventId();
        try {
            ObjectNode envelope = objectMapper.createObjectNode();
            envelope.put("eventId", record.eventId());
            envelope.put("eventType", record.payloadType());
            envelope.put("occurredAt", String.valueOf(record.occurredAt()));
            envelope.set("payload", objectMapper.valueToTree(payload));
            String json = objectMapper.writeValueAsString(envelope);
            template.send(topic, key, json).get(15, TimeUnit.SECONDS);
            log.debug("Outbox event {} published to Kafka topic {}", record.eventId(), topic);
        } catch (Exception ex) {
            throw new IllegalStateException("Kafka publish failed for event " + record.eventId()
                    + " topic " + topic + ": " + ex.getMessage(), ex);
        }
    }
}
