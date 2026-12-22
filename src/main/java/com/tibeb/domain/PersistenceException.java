package com.tibeb.domain;

/**
 * Thrown when database initialization, migration, backup/restore, or JDBC access fails.
 */
public class PersistenceException extends TibebException {

    public PersistenceException(String message) {
        super(message);
    }

    public PersistenceException(String message, Throwable cause) {
        super(message, cause);
    }
}
