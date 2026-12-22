package com.tibeb.domain;

import java.time.Instant;
import java.time.LocalDate;

/**
 * Joined sales ledger row including product, artisan, and voiding admin username for #9 and #10.
 */
public record SaleLedgerView(
        long id,
        String saleReference,
        long productId,
        String productSku,
        String productName,
        long artisanId,
        String artisanName,
        int quantity,
        MoneySantim unitPrice,
        MoneySantim totalAmount,
        MoneySantim artisanEarning,
        DistributionChannel distributionChannel,
        String destinationInfo,
        LocalDate saleDate,
        String notes,
        SaleRecordStatus recordStatus,
        String voidReason,
        Instant voidedAt,
        String voidedByUsername,
        Instant createdAt
) {
}
