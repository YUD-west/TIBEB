package com.tibeb.domain;

/**
 * Base runtime exception for all domain, persistence, and service errors in TIBEB.
 */
public class TibebException extends RuntimeException {

    public TibebException(String message) {
        super(message);
    }

    public TibebException(String message, Throwable cause) {
        super(message, cause);
    }
}
