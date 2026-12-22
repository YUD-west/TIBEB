package com.tibeb.domain;

/**
 * Thrown when an operation requires an authenticated administrator session.
 */
public class AuthorizationException extends TibebException {

    public AuthorizationException(String message) {
        super(message);
    }
}
