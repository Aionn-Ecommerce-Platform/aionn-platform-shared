package com.aionn.platform.messaging.event;

import java.util.Collection;

public interface IntegrationEventPublisher {

    void publish(IntegrationEvent event);

    default void publishAll(Collection<IntegrationEvent> events) {
        if (events == null) {
            return;
        }
        events.forEach(this::publish);
    }
}