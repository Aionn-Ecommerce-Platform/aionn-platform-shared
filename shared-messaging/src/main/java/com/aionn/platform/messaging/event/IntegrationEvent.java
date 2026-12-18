package com.aionn.platform.messaging.event;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

/** Runtime integration event contract for the shared outbox/inbox pipeline. */
public interface IntegrationEvent {

    String eventId();

    Instant occurredAt();

    default String eventType() {
        return this.getClass().getName();
    }

    default String aggregateType() {
        return eventType();
    }

    default String aggregateId() {
        return eventId();
    }

    interface OrderScoped extends IntegrationEvent {
        String orderId();

        @Override
        default String aggregateType() {
            return "Order";
        }

        @Override
        default String aggregateId() {
            return orderId();
        }
    }

    interface PaymentScoped extends IntegrationEvent {
        String paymentId();

        @Override
        default String aggregateType() {
            return "Payment";
        }

        @Override
        default String aggregateId() {
            return paymentId();
        }
    }

    interface ShipmentScoped extends IntegrationEvent {
        String shipmentId();

        @Override
        default String aggregateType() {
            return "Shipment";
        }

        @Override
        default String aggregateId() {
            return shipmentId();
        }
    }

    interface UserScoped extends IntegrationEvent {
        String userId();

        @Override
        default String aggregateType() {
            return "User";
        }

        @Override
        default String aggregateId() {
            return userId();
        }
    }

    static String requireEventId(String eventId) {
        String normalized = Objects.requireNonNull(eventId, "eventId must not be null").trim();
        if (normalized.isEmpty()) {
            throw new IllegalArgumentException("eventId must not be blank");
        }
        return normalized;
    }

    static Instant defaultOccurredAt(Instant occurredAt) {
        return occurredAt != null ? occurredAt : Instant.now(Clock.systemUTC());
    }

    static <T> List<T> freezeList(List<T> items, String fieldName) {
        Objects.requireNonNull(items, fieldName + " must not be null");
        return List.copyOf(items);
    }
}