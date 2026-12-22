package com.tibeb.domain;

/**
 * Thrown on uniqueness violations or restricted delete/update conflicts.
 */
public class DuplicateOrConflictException extends TibebException {

    public DuplicateOrConflictException(String message) {
        super(message);
    }

    public DuplicateOrConflictException(String message, Throwable cause) {
        super(message, cause);
    }
}
