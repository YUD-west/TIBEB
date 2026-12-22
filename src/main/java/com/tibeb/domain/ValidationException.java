package com.tibeb.domain;

/**
 * Thrown when user input or entity state violates domain validation rules.
 */
public class ValidationException extends TibebException {

    public ValidationException(String message) {
        super(message);
    }
}
