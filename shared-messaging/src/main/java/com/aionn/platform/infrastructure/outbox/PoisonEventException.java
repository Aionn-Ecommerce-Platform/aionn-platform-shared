package com.aionn.platform.infrastructure.outbox;

/**
 * Raised when a Kafka record can never be processed successfully (malformed JSON, disallowed
 * event type, unknown payload class or missing payload). The listener container does not retry
 * it and publishes the record straight to {@code <topic>.DLT} for inspection.
 */
public class PoisonEventException extends RuntimeException {

    public PoisonEventException(String message) {
        super(message);
    }

    public PoisonEventException(String message, Throwable cause) {
        super(message, cause);
    }
}
