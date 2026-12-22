package com.tibeb.domain;

/**
 * Contract for domain entities supporting ACTIVE / ARCHIVED lifecycle management.
 */
public interface Archivable {

    ArchivalStatus getStatus();

    default boolean isActive() {
        return getStatus() == ArchivalStatus.ACTIVE;
    }
}
