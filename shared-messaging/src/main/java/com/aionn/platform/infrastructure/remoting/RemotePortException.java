package com.aionn.platform.infrastructure.remoting;

public class RemotePortException extends RuntimeException {

    public RemotePortException(String message) {
        super(message);
    }

    public RemotePortException(String message, Throwable cause) {
        super(message, cause);
    }
}
