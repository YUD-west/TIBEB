package com.tibeb.domain;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MoneySantimTest {

    @Test
    void parsesAndFormatsExactEtbValuesWithoutFloatingPointDrift() {
        MoneySantim price = MoneySantim.parseBoundedUnitPriceEtb("1,250.50");
        assertEquals(125_050L, price.getSantim());
        assertEquals("1,250.50 ETB", price.toEtbFormatted());
        assertEquals("1250.50", price.toEtbPlainString());

        MoneySantim total = price.multiplyQuantity(3);
        assertEquals(375_150L, total.getSantim());
        assertEquals("3,751.50 ETB", total.toEtbFormatted());
    }

    @Test
    void rejectsNegativeAndExcessDecimalPrecision() {
        assertThrows(ValidationException.class, () -> MoneySantim.parseEtb("-1.00"));
        assertThrows(ValidationException.class, () -> MoneySantim.parseEtb("10.123"));
        assertThrows(ValidationException.class, () -> MoneySantim.parseEtb("abc"));
    }

    @Test
    void enforcesSafeMaximumBoundsAndPreventsOverflow() {
        MoneySantim maxPrice = MoneySantim.ofBoundedUnitPriceSantim(MoneySantim.MAX_UNIT_PRICE_SANTIM);
        MoneySantim maxTotal = maxPrice.multiplyQuantity(MoneySantim.MAX_SALE_QUANTITY);
        assertEquals(10_000_000_000_000_000L, maxTotal.getSantim());

        assertThrows(ValidationException.class,
                () -> MoneySantim.ofBoundedUnitPriceSantim(MoneySantim.MAX_UNIT_PRICE_SANTIM + 1L));
        assertThrows(ValidationException.class,
                () -> maxPrice.multiplyQuantity(MoneySantim.MAX_SALE_QUANTITY + 1));
        assertThrows(ValidationException.class,
                () -> MoneySantim.ofSantim(Long.MAX_VALUE).add(MoneySantim.ofSantim(1L)));
    }
}
