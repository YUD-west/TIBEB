package com.tibeb.service;

import com.tibeb.domain.DuplicateOrConflictException;

import java.util.Collection;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Shared unique business-code suggestion and collision-safe retry support for ART/SKU/SAL codes.
 * Retries ONLY on confirmed UNIQUE code collisions (COLLATE NOCASE) while propagating FK/trigger
 * conflicts immediately.
 */
final class CodeGenerationSupport {

    static final int MAX_COLLISION_RETRIES = 10;

    private CodeGenerationSupport() {
    }

    static String suggestNextCode(String prefix, int year, Collection<String> existingCodes) {
        Set<String> occupiedLower = new HashSet<>();
        int maxSeq = scanMaxSequence(prefix, year, existingCodes, occupiedLower);
        int candidateSeq = maxSeq + 1;
        String candidate = formatCode(prefix, year, candidateSeq);
        while (occupiedLower.contains(candidate.toLowerCase(Locale.ROOT))) {
            candidateSeq++;
            candidate = formatCode(prefix, year, candidateSeq);
        }
        return candidate;
    }

    static <T> T insertWithCollisionRetry(
            String suppliedCode,
            String prefix,
            int year,
            Supplier<Collection<String>> existingCodesSupplier,
            Function<String, Boolean> codeExistsCheck,
            Function<String, T> inserter) {
        if (suppliedCode != null && !suppliedCode.trim().isEmpty()) {
            return inserter.apply(suppliedCode.trim());
        }

        Set<String> occupiedLower = new HashSet<>();
        int maxSeq = scanMaxSequence(prefix, year, existingCodesSupplier.get(), occupiedLower);
        int candidateSeq = maxSeq + 1;

        for (int attempt = 0; attempt < MAX_COLLISION_RETRIES; attempt++) {
            String candidate = formatCode(prefix, year, candidateSeq);
            while (occupiedLower.contains(candidate.toLowerCase(Locale.ROOT))) {
                candidateSeq++;
                candidate = formatCode(prefix, year, candidateSeq);
            }
            try {
                return inserter.apply(candidate);
            } catch (DuplicateOrConflictException ex) {
                boolean isUniqueMessage = ex.getMessage() != null
                        && ex.getMessage().toUpperCase(Locale.ROOT).contains("UNIQUE");
                boolean isCodeCollision = isUniqueMessage && Boolean.TRUE.equals(codeExistsCheck.apply(candidate));
                if (!isCodeCollision) {
                    throw ex;
                }
                occupiedLower.add(candidate.toLowerCase(Locale.ROOT));
                candidateSeq++;
                if (attempt == MAX_COLLISION_RETRIES - 1) {
                    throw new DuplicateOrConflictException(
                            "Exhausted " + MAX_COLLISION_RETRIES + " retries generating unique "
                                    + prefix + " business code after collision on " + candidate + ".",
                            ex);
                }
            }
        }
        throw new DuplicateOrConflictException("Failed to allocate unique " + prefix + " code.");
    }

    private static int scanMaxSequence(String prefix, int year, Collection<String> existingCodes, Set<String> occupiedLower) {
        String yearPrefixLower = (prefix + "-" + String.format("%04d-", year)).toLowerCase(Locale.ROOT);
        int maxSeq = 0;
        if (existingCodes != null) {
            for (String code : existingCodes) {
                if (code == null) {
                    continue;
                }
                String trimmed = code.trim();
                String lower = trimmed.toLowerCase(Locale.ROOT);
                occupiedLower.add(lower);
                if (lower.startsWith(yearPrefixLower)) {
                    String suffix = lower.substring(yearPrefixLower.length());
                    try {
                        int parsed = Integer.parseInt(suffix);
                        if (parsed > maxSeq) {
                            maxSeq = parsed;
                        }
                    } catch (NumberFormatException ignored) {
                        // Ignore non-numeric custom codes matching prefix
                    }
                }
            }
        }
        return maxSeq;
    }

    private static String formatCode(String prefix, int year, int sequence) {
        return String.format("%s-%04d-%04d", prefix, year, sequence);
    }
}
