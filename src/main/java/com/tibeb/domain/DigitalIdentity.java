package com.tibeb.domain;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Objects;

/**
 * Unique 1:1 digital product passport and offline QR payload snapshot.
 */
public class DigitalIdentity extends BaseEntity implements Identifiable {

    public static final int MAX_QR_PAYLOAD_BYTES = 850;
    public static final int CHECKSUM_HEX_LENGTH = 64;

    private Long productId;
    private String passportCode;
    private String qrPayload;
    private String payloadChecksum;
    private IdentityStatus status;
    private Instant issuedAt;

    public DigitalIdentity() {
        this.passportCode = "";
        this.qrPayload = "";
        this.payloadChecksum = "";
        this.status = IdentityStatus.ACTIVE;
        this.issuedAt = Instant.now();
    }

    public DigitalIdentity(Long id, Long productId, String passportCode, String qrPayload,
                           String payloadChecksum, IdentityStatus status,
                           Instant issuedAt, Instant updatedAt) {
        super(id, issuedAt, updatedAt);
        this.productId = productId;
        this.passportCode = safeTrim(passportCode);
        this.qrPayload = qrPayload != null ? qrPayload : "";
        this.payloadChecksum = safeTrim(payloadChecksum);
        this.status = status != null ? status : IdentityStatus.ACTIVE;
        this.issuedAt = issuedAt != null ? issuedAt : Instant.now();
    }

    public Long getProductId() {
        return productId;
    }

    public void setProductId(Long productId) {
        this.productId = Objects.requireNonNull(productId, "productId");
    }

    public String getPassportCode() {
        return passportCode;
    }

    public void setPassportCode(String passportCode) {
        this.passportCode = requireNonBlank(passportCode, "Passport code");
    }

    public String getQrPayload() {
        return qrPayload;
    }

    public void setQrPayload(String qrPayload) {
        String checked = requireNonBlank(qrPayload, "QR payload");
        if (checked.getBytes(StandardCharsets.UTF_8).length > MAX_QR_PAYLOAD_BYTES) {
            throw new ValidationException(
                    "QR payload exceeds maximum " + MAX_QR_PAYLOAD_BYTES + " UTF-8 bytes.");
        }
        this.qrPayload = checked;
    }

    public String getPayloadChecksum() {
        return payloadChecksum;
    }

    public void setPayloadChecksum(String payloadChecksum) {
        String trimmed = requireNonBlank(payloadChecksum, "Payload checksum");
        if (trimmed.length() != CHECKSUM_HEX_LENGTH) {
            throw new ValidationException("Payload checksum must be a 64-character SHA-256 hex digest.");
        }
        this.payloadChecksum = trimmed;
    }

    public IdentityStatus getStatus() {
        return status;
    }

    public void setStatus(IdentityStatus status) {
        this.status = Objects.requireNonNull(status, "status");
    }

    public Instant getIssuedAt() {
        return issuedAt;
    }

    public void setIssuedAt(Instant issuedAt) {
        this.issuedAt = Objects.requireNonNull(issuedAt, "issuedAt");
    }

    @Override
    public String getIdentityCode() {
        return passportCode;
    }

    @Override
    public String getDisplayLabel() {
        return passportCode + " [" + status + "]";
    }

    @Override
    public void validate() {
        if (productId == null || productId <= 0) {
            throw new ValidationException("Product is required for a digital identity.");
        }
        requireNonBlank(passportCode, "Passport code");
        requireNonBlank(qrPayload, "QR payload");
        if (qrPayload.getBytes(StandardCharsets.UTF_8).length > MAX_QR_PAYLOAD_BYTES) {
            throw new ValidationException(
                    "QR payload exceeds maximum " + MAX_QR_PAYLOAD_BYTES + " UTF-8 bytes.");
        }
        if (payloadChecksum == null || payloadChecksum.length() != CHECKSUM_HEX_LENGTH) {
            throw new ValidationException("Payload checksum must be 64 characters.");
        }
        if (status == null) {
            throw new ValidationException("Digital identity status is required.");
        }
    }
}
