package com.netscanner.model;

/** Structured error returned by the Python engine in the shared response envelope. */
public record EngineError(String code, String message) {
}
