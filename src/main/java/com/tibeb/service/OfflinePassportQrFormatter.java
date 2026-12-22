package com.tibeb.service;

import com.tibeb.domain.DigitalIdentity;
import com.tibeb.domain.PersistenceException;
import com.tibeb.domain.ValidationException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.text.Normalizer;
import java.util.HexFormat;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Canonicalizes a Product Passport into an NFC-normalized, LF-delimited, codepoint- and
 * surrogate-pair-safe 9-line UTF-8 plain-text payload capped at 850 bytes, with payload-only SHA-256.
 */
public final class OfflinePassportQrFormatter implements QrPayloadFormatter {

    public static final String DEFAULT_STORY = "Recorded in TIBEB Ethiopian Craft Registry.";
    public static final int MAX_PRODUCT_BYTES = 100;
    public static final int MAX_ARTISAN_BYTES = 110;
    public static final int MAX_ORIGIN_BYTES = 90;
    public static final int MAX_CATEGORY_BYTES = 60;
    public static final int MAX_MATERIALS_BYTES = 130;
    public static final int MAX_PASSPORT_CODE_BYTES = 48;

    private static final Pattern WHITESPACE_AND_CONTROLS = Pattern.compile("[\\r\\n\\t\\p{IsWhite_Space}]+");

    @Override
    public String format(PassportSnapshot snapshot) {
        Objects.requireNonNull(snapshot, "snapshot");

        String passportCode = ValidationSupport.requireNonBlank(
                normalizeField(snapshot.passportCode()), "Passport code");
        if (utf8Length(passportCode) > MAX_PASSPORT_CODE_BYTES) {
            throw new ValidationException(
                    "Passport code exceeds maximum " + MAX_PASSPORT_CODE_BYTES + " UTF-8 bytes.");
        }
        String product = truncateField(
                ValidationSupport.requireNonBlank(normalizeField(snapshot.productName()), "Product name"),
                MAX_PRODUCT_BYTES);

        String artisanName = ValidationSupport.requireNonBlank(
                normalizeField(snapshot.artisanFullName()), "Artisan full name");
        String town = normalizeField(snapshot.artisanTownOrCommunity());
        String artisanRegion = ValidationSupport.requireNonBlank(
                normalizeField(snapshot.artisanRegion()), "Artisan region");
        String location = town.isEmpty() ? artisanRegion : town + ", " + artisanRegion;
        String artisan = truncateField(artisanName + " (" + location + ")", MAX_ARTISAN_BYTES);

        String originName = ValidationSupport.requireNonBlank(normalizeField(snapshot.originName()), "Origin name");
        String originRegion = ValidationSupport.requireNonBlank(
                normalizeField(snapshot.originRegion()), "Origin region");
        String origin = truncateField(originName + ", " + originRegion, MAX_ORIGIN_BYTES);

        String category = truncateField(
                ValidationSupport.requireNonBlank(normalizeField(snapshot.craftCategoryName()), "Craft category"),
                MAX_CATEGORY_BYTES);
        String materials = truncateField(
                ValidationSupport.requireNonBlank(normalizeField(snapshot.materials()), "Materials"),
                MAX_MATERIALS_BYTES);

        String rawStory = normalizeField(snapshot.storySummary());
        String story = rawStory.isEmpty() ? DEFAULT_STORY : rawStory;

        String header = "TIBEB DIGITAL PRODUCT PASSPORT\n"
                + "Passport ID: " + passportCode + "\n"
                + "Product: " + product + "\n"
                + "Artisan: " + artisan + "\n"
                + "Origin: " + origin + "\n"
                + "Craft Category: " + category + "\n"
                + "Materials: " + materials + "\n"
                + "Story: ";
        String footer = "\nTIBEB Desktop Lookup: " + passportCode;

        int fixedBytes = utf8Length(header) + utf8Length(footer);
        int remainingStoryBytes = Math.max(0, DigitalIdentity.MAX_QR_PAYLOAD_BYTES - fixedBytes);
        String boundedStory = truncateStory(story, passportCode, remainingStoryBytes);

        return header + boundedStory + footer;
    }

    public static String sha256Hex(String payload) {
        Objects.requireNonNull(payload, "payload");
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(payload.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException ex) {
            throw new PersistenceException("SHA-256 digest algorithm unavailable.", ex);
        }
    }

    static String normalizeField(String raw) {
        if (raw == null) {
            return "";
        }
        String nfc = Normalizer.normalize(raw, Normalizer.Form.NFC);
        return WHITESPACE_AND_CONTROLS.matcher(nfc).replaceAll(" ").trim();
    }

    private static String truncateField(String value, int maxBytes) {
        if (utf8Length(value) <= maxBytes) {
            return value;
        }
        String ellipsis = "...";
        int ellipsisBytes = ellipsis.length();
        if (maxBytes <= ellipsisBytes) {
            return takeFittingCodepoints(value, maxBytes, false);
        }
        String head = takeFittingCodepoints(value, maxBytes - ellipsisBytes, false).trim();
        return head + ellipsis;
    }

    private static String truncateStory(String story, String passportCode, int maxBytes) {
        if (utf8Length(story) <= maxBytes) {
            return story;
        }
        String suffix = "... [Full story in TIBEB Desktop: " + passportCode + "]";
        int suffixBytes = utf8Length(suffix);
        if (maxBytes <= suffixBytes) {
            return takeFittingCodepoints(suffix, maxBytes, false);
        }
        int contentBudget = maxBytes - suffixBytes;
        String head = takeFittingCodepoints(story, contentBudget, true);
        return head + suffix;
    }

    private static String takeFittingCodepoints(String text, int maxBytes, boolean preferSpaceBoundary) {
        int byteCount = 0;
        int lastFittingEnd = 0;
        int lastSpaceEnd = -1;
        int offset = 0;
        while (offset < text.length()) {
            int cp = text.codePointAt(offset);
            int charCount = Character.charCount(cp);
            int cpBytes = utf8CodePointLength(cp);
            if (byteCount + cpBytes > maxBytes) {
                break;
            }
            byteCount += cpBytes;
            offset += charCount;
            lastFittingEnd = offset;
            if (cp == ' ') {
                lastSpaceEnd = offset - 1;
            }
        }
        if (lastFittingEnd == 0) {
            return "";
        }
        if (preferSpaceBoundary && lastSpaceEnd > 0) {
            return text.substring(0, lastSpaceEnd);
        }
        return text.substring(0, lastFittingEnd);
    }

    private static int utf8Length(String value) {
        return value.getBytes(StandardCharsets.UTF_8).length;
    }

    private static int utf8CodePointLength(int cp) {
        if (cp <= 0x7F) {
            return 1;
        }
        if (cp <= 0x7FF) {
            return 2;
        }
        if (cp <= 0xFFFF) {
            return 3;
        }
        return 4;
    }
}
