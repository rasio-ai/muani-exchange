package com.rasio.exchange.matching.durability;

/**
 * The durable state (snapshot / WAL) of a symbol cannot be trusted: corruption, a gap in the command sequence or
 * a replay that does not reproduce the logged fills. The engine reacts by quarantining the state and falling back
 * to the legacy DB bootstrap.
 */
public class RecoveryException extends RuntimeException {
    public RecoveryException(String message) {
        super(message);
    }

    public RecoveryException(String message, Throwable cause) {
        super(message, cause);
    }
}
