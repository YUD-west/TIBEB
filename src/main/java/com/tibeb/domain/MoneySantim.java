package com.tibeb.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;
import java.util.Objects;

/**
 * Immutable monetary value represented in exact integer minor currency units (santim).
 * 1 Ethiopian Birr (ETB) = 100 santim. Zero floating-point arithmetic is used.
 */
public final class MoneySantim implements Comparable<MoneySantim> {

    public static final long MAX_UNIT_PRICE_SANTIM = 10_000_000_000L; // 100,000,000.00 ETB
    public static final int MAX_SALE_QUANTITY = 1_000_000;
    public static final MoneySantim ZERO = new MoneySantim(0L);

    private final long santim;

    private MoneySantim(long santim) {
        if (santim < 0L) {
            throw new ValidationException("Monetary amount cannot be negative.");
        }
        this.santim = santim;
    }

    /**
     * Creates a non-negative MoneySantim from raw santim minor units.
     */
    public static MoneySantim ofSantim(long santim) {
        return new MoneySantim(santim);
    }

    /**
     * Creates a unit price bounded within [0, MAX_UNIT_PRICE_SANTIM].
     */
    public static MoneySantim ofBoundedUnitPriceSantim(long santim) {
        if (santim < 0L || santim > MAX_UNIT_PRICE_SANTIM) {
            throw new ValidationException(
                    "Unit price must be between 0.00 ETB and 100,000,000.00 ETB.");
        }
        return new MoneySantim(santim);
    }

    /**
     * Parses a decimal ETB string (up to 2 decimal places) into exact bounded unit-price santim.
     */
    public static MoneySantim parseBoundedUnitPriceEtb(String etbText) {
        MoneySantim parsed = parseEtb(etbText);
        if (parsed.santim > MAX_UNIT_PRICE_SANTIM) {
            throw new ValidationException(
                    "Unit price cannot exceed 100,000,000.00 ETB.");
        }
        return parsed;
    }

    /**
     * Parses a non-negative decimal ETB string (up to 2 decimal places) into exact santim.
     */
    public static MoneySantim parseEtb(String etbText) {
        if (etbText == null || etbText.trim().isEmpty()) {
            throw new ValidationException("Monetary amount is required.");
        }
        String normalized = etbText.trim().replace(",", "");
        BigDecimal decimal;
        try {
            decimal = new BigDecimal(normalized);
        } catch (NumberFormatException ex) {
            throw new ValidationException("Invalid monetary amount: " + etbText);
        }
        if (decimal.compareTo(BigDecimal.ZERO) < 0) {
            throw new ValidationException("Monetary amount cannot be negative.");
        }
        if (decimal.scale() > 2) {
            try {
                decimal = decimal.setScale(2, RoundingMode.UNNECESSARY);
            } catch (ArithmeticException ex) {
                throw new ValidationException("Monetary amount cannot have more than 2 decimal places.");
            }
        }
        try {
            long minorUnits = decimal.movePointRight(2).longValueExact();
            return new MoneySantim(minorUnits);
        } catch (ArithmeticException ex) {
            throw new ValidationException("Monetary amount exceeds supported 64-bit integer range.");
        }
    }

    public long getSantim() {
        return santim;
    }

    public BigDecimal toEtbBigDecimal() {
        return BigDecimal.valueOf(santim, 2);
    }

    public String toEtbPlainString() {
        return toEtbBigDecimal().toPlainString();
    }

    public String toEtbFormatted() {
        DecimalFormat fmt = new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(Locale.US));
        return fmt.format(toEtbBigDecimal()) + " ETB";
    }

    public MoneySantim multiplyQuantity(int quantity) {
        if (quantity <= 0 || quantity > MAX_SALE_QUANTITY) {
            throw new ValidationException(
                    "Quantity must be between 1 and " + MAX_SALE_QUANTITY + ".");
        }
        try {
            return new MoneySantim(Math.multiplyExact(this.santim, (long) quantity));
        } catch (ArithmeticException ex) {
            throw new ValidationException("Calculated total amount exceeds supported range.");
        }
    }

    public MoneySantim add(MoneySantim other) {
        Objects.requireNonNull(other, "other");
        try {
            return new MoneySantim(Math.addExact(this.santim, other.santim));
        } catch (ArithmeticException ex) {
            throw new ValidationException("Summed monetary total exceeds supported range.");
        }
    }

    @Override
    public int compareTo(MoneySantim other) {
        return Long.compare(this.santim, other.santim);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof MoneySantim that)) return false;
        return santim == that.santim;
    }

    @Override
    public int hashCode() {
        return Long.hashCode(santim);
    }

    @Override
    public String toString() {
        return toEtbFormatted();
    }
}
