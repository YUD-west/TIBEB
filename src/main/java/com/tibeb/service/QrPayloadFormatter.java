package com.tibeb.service;

/**
 * Polymorphic contract for formatting an offline passport snapshot into a canonical QR payload.
 */
public interface QrPayloadFormatter {

    String format(PassportSnapshot snapshot);
}
