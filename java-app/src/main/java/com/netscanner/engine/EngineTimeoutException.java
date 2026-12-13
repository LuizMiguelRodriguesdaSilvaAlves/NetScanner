package com.netscanner.engine;

/** Indicates that the Python engine exceeded its configured process timeout. */
public final class EngineTimeoutException extends EngineCommunicationException {
    public EngineTimeoutException(String message) {
        super(message);
    }
}
