package com.tibeb.service;

import com.tibeb.domain.MoneySantim;
import com.tibeb.domain.SaleLedgerView;
import com.tibeb.domain.SaleRecordStatus;
import com.tibeb.domain.SalesAuditSummary;
import com.tibeb.persistence.SaleRecordDao;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Filter-aware Sales & Earnings Audit Report surfacing recorded totals, voided audit totals,
 * and explicit [VOIDED] audit details over the append-only sales ledger (#10).
 */
public class SalesAndEarningsReport implements ReportGenerator<SaleLedgerView> {

    private static final List<String> HEADERS = List.of(
            "Sale Reference",
            "Sale Date",
            "Product SKU",
            "Product Name",
            "Artisan",
            "Quantity",
            "Unit Price (ETB)",
            "Total Amount (ETB)",
            "Artisan Earning (ETB)",
            "Channel",
            "Record Status",
            "Void Reason",
            "Voided At",
            "Voided By"
    );

    private final SaleRecordDao saleRecordDao;

    public SalesAndEarningsReport(SaleRecordDao saleRecordDao) {
        this.saleRecordDao = Objects.requireNonNull(saleRecordDao, "saleRecordDao");
    }

    @Override
    public String getReportTitle() {
        return "Sales & Earnings Report";
    }

    @Override
    public List<String> getColumnHeaders() {
        return HEADERS;
    }

    @Override
    public ReportTableData generate(ReportFilter filter) {
        ReportFilter effective = ReportFilter.normalize(filter);
        List<SaleLedgerView> daoRows = saleRecordDao.findLedgerViews(effective.saleRecordStatus());

        List<SaleLedgerView> filtered = daoRows.stream()
                .filter(row -> withinDates(row.saleDate(), effective.fromDate(), effective.toDate()))
                .toList();

        // Always aggregate from the single-query filtered snapshot to avoid cross-transaction skew.
        SalesAuditSummary summary = summarizeFiltered(filtered);

        List<List<String>> rows = new ArrayList<>(filtered.size());
        for (SaleLedgerView row : filtered) {
            String statusDisplay = row.recordStatus() == SaleRecordStatus.VOIDED
                    ? "[VOIDED]"
                    : SaleRecordStatus.RECORDED.name();

            rows.add(List.of(
                    row.saleReference(),
                    row.saleDate().toString(),
                    row.productSku(),
                    row.productName(),
                    row.artisanName(),
                    Integer.toString(row.quantity()),
                    row.unitPrice().toEtbFormatted(),
                    row.totalAmount().toEtbFormatted(),
                    row.artisanEarning().toEtbFormatted(),
                    row.distributionChannel().name(),
                    statusDisplay,
                    row.voidReason() != null ? row.voidReason() : "",
                    row.voidedAt() != null ? row.voidedAt().toString() : "",
                    row.voidedByUsername() != null ? row.voidedByUsername() : ""
            ));
        }

        List<String> summaryLines = List.of(
                "Displayed Ledger Entries: " + filtered.size(),
                "Recorded Sales Count: " + summary.recordedCount(),
                "Recorded Units Sold: " + summary.recordedUnits(),
                "Recorded Total Revenue: " + summary.recordedTotalAmount().toEtbFormatted(),
                "Recorded Artisan Earnings: " + summary.recordedArtisanEarnings().toEtbFormatted(),
                "Voided Sales Count (Excluded from Revenue): " + summary.voidedCount(),
                "Voided Units (Excluded from Revenue): " + summary.voidedUnits(),
                "Voided Total Amount (Excluded from Revenue): " + summary.voidedTotalAmount().toEtbFormatted()
        );
        return new ReportTableData(getReportTitle(), HEADERS, rows, summaryLines);
    }

    static SalesAuditSummary summarizeFiltered(List<SaleLedgerView> rows) {
        long recordedCount = 0L;
        long recordedUnits = 0L;
        MoneySantim recordedTotal = MoneySantim.ZERO;
        MoneySantim recordedEarnings = MoneySantim.ZERO;
        long voidedCount = 0L;
        long voidedUnits = 0L;
        MoneySantim voidedTotal = MoneySantim.ZERO;

        for (SaleLedgerView row : rows) {
            if (row.recordStatus() == SaleRecordStatus.VOIDED) {
                voidedCount++;
                voidedUnits = Math.addExact(voidedUnits, row.quantity());
                voidedTotal = voidedTotal.add(row.totalAmount());
            } else {
                recordedCount++;
                recordedUnits = Math.addExact(recordedUnits, row.quantity());
                recordedTotal = recordedTotal.add(row.totalAmount());
                recordedEarnings = recordedEarnings.add(row.artisanEarning());
            }
        }
        return new SalesAuditSummary(
                recordedCount,
                recordedUnits,
                recordedTotal,
                recordedEarnings,
                voidedCount,
                voidedUnits,
                voidedTotal
        );
    }

    private static boolean withinDates(LocalDate date, LocalDate fromDate, LocalDate toDate) {
        if (date == null) {
            return false;
        }
        if (fromDate != null && date.isBefore(fromDate)) {
            return false;
        }
        return toDate == null || !date.isAfter(toDate);
    }
}
