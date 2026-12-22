package com.tibeb.service;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import com.tibeb.domain.DigitalIdentity;
import com.tibeb.domain.IdentityStatus;
import com.tibeb.domain.PersistenceException;
import com.tibeb.domain.ValidationException;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

/**
 * Admin-enforced offline ZXing QR code renderer and PNG label exporter (#6).
 * Only ACTIVE digital identities may be rendered or exported.
 */
public class QrCodeService {

    public static final int DEFAULT_QR_SIZE_PX = 360;

    private final DigitalIdentityService digitalIdentityService;
    private final AuthService authService;

    public QrCodeService(DigitalIdentityService digitalIdentityService,
                         AuthService authService) {
        this.digitalIdentityService = Objects.requireNonNull(digitalIdentityService, "digitalIdentityService");
        this.authService = Objects.requireNonNull(authService, "authService");
    }

    public BufferedImage renderQrImage(long productId, int sizePx) {
        authService.requireAuthenticatedAdmin();
        DigitalIdentity identity = loadActiveIdentity(productId);
        BitMatrix matrix = encodeMatrix(identity.getQrPayload(), sizePx);
        return MatrixToImageWriter.toBufferedImage(matrix);
    }

    public Path exportQrPng(long productId, Path destinationFile, int sizePx) {
        authService.requireAuthenticatedAdmin();
        if (destinationFile == null) {
            throw new ValidationException("Destination PNG path is required.");
        }
        DigitalIdentity identity = loadActiveIdentity(productId);
        BitMatrix matrix = encodeMatrix(identity.getQrPayload(), sizePx);
        Path normalized = destinationFile.toAbsolutePath().normalize();
        try {
            Path parent = normalized.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            MatrixToImageWriter.writeToPath(matrix, "PNG", normalized);
            return normalized;
        } catch (IOException ex) {
            throw new PersistenceException("Failed to export QR PNG to " + normalized, ex);
        }
    }

    private DigitalIdentity loadActiveIdentity(long productId) {
        long validProductId = ValidationSupport.requirePositiveId(productId, "Product ID");
        DigitalIdentity identity = digitalIdentityService.findByProductId(validProductId)
                .orElseThrow(() -> new ValidationException(
                        "Cannot generate QR code: no digital identity exists for product id=" + validProductId));
        if (identity.getStatus() != IdentityStatus.ACTIVE) {
            throw new ValidationException(
                    "Cannot render or export QR code for a REVOKED digital identity (" + identity.getPassportCode() + ").");
        }
        // Verify payload stays valid/well-formed
        if (identity.getQrPayload() == null || identity.getQrPayload().isBlank()
                || identity.getQrPayload().getBytes(StandardCharsets.UTF_8).length > DigitalIdentity.MAX_QR_PAYLOAD_BYTES) {
            throw new ValidationException("Stored QR payload is invalid or exceeds 850 UTF-8 bytes.");
        }
        return identity;
    }

    private static BitMatrix encodeMatrix(String payload, int sizePx) {
        if (sizePx < 64 || sizePx > 2048) {
            throw new ValidationException("QR image size must be between 64 and 2048 pixels.");
        }
        Map<EncodeHintType, Object> hints = new EnumMap<>(EncodeHintType.class);
        hints.put(EncodeHintType.CHARACTER_SET, StandardCharsets.UTF_8.name());
        hints.put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M);
        hints.put(EncodeHintType.MARGIN, 2);
        try {
            return new QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, sizePx, sizePx, hints);
        } catch (WriterException ex) {
            throw new PersistenceException("Failed to encode QR matrix.", ex);
        }
    }
}
