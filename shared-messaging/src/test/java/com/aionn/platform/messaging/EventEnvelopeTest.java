package com.aionn.platform.messaging;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class EventEnvelopeTest {

    @Test
    void createsEnvelope() {
        EventEnvelope<String> envelope = EventEnvelope.of("order.placed.v1", "order-1");
        assertNotNull(envelope.eventId());
        assertEquals("order.placed.v1", envelope.eventType());
    }
}