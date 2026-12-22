package com.tibeb.persistence;

import com.tibeb.domain.DigitalIdentity;
import com.tibeb.domain.IdentityStatus;

import java.util.Optional;

/**
 * Persistence operations for 1:1 digital product identities and QR payload snapshots.
 */
public interface DigitalIdentityDao extends Dao<DigitalIdentity, Long> {

    DigitalIdentity insert(DigitalIdentity identity);

    void updatePayloadAndChecksum(long identityId, String qrPayload, String payloadChecksum);

    void updateStatus(long identityId, IdentityStatus status);

    Optional<DigitalIdentity> findByProductId(long productId);

    Optional<DigitalIdentity> findByPassportCode(String passportCode);
}
