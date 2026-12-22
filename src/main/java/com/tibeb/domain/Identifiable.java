package com.tibeb.domain;

/**
 * Contract for domain entities bearing a human-readable identity code.
 */
public interface Identifiable {

    String getIdentityCode();

    String getDisplayLabel();
}
