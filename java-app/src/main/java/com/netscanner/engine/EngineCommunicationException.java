package com.netscanner.engine;

/** Signals Python process startup, transport, or response-validation failures. */
public class EngineCommunicationException extends RuntimeException {
    public EngineCommunicationException(String message) {
        super(message);
    }

    public EngineCommunicationException(String message, Throwable cause) {
        super(message, cause);
    }
}
