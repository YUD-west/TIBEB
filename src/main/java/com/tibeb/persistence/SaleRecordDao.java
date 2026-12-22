package com.tibeb.persistence;

import com.tibeb.domain.SaleLedgerView;
import com.tibeb.domain.SaleRecord;
import com.tibeb.domain.SaleRecordStatus;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Persistence operations for the append-only sales and product distribution ledger.
 */
public interface SaleRecordDao extends Dao<SaleRecord, Long> {

    SaleRecord insert(SaleRecord sale);

    void voidSale(long saleId, String voidReason, Instant voidedAt, long voidedByAdminId);

    Optional<SaleRecord> findByReference(String saleReference);

    List<SaleLedgerView> findLedgerViews(SaleRecordStatus statusFilter);
}
