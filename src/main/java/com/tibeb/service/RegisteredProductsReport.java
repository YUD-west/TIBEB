package com.tibeb.service;

import com.tibeb.domain.MoneySantim;
import com.tibeb.domain.ProductReportRow;
import com.tibeb.persistence.ReportQueryDao;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Intentionally all-time cumulative report summarizing products, digital identities, and sales/void counts.
 */
public class RegisteredProductsReport implements ReportGenerator<ProductReportRow> {

    private static final List<String> HEADERS = List.of(
            "Product SKU",
            "Product Name",
            "Artisan",
            "Category",
            "Product Status",
            "Passport Code",
            "Passport Status",
            "Recorded Units",
            "Recorded Revenue (ETB)",
            "Voided Sales"
    );

    private final ReportQueryDao reportQueryDao;

    public RegisteredProductsReport(ReportQueryDao reportQueryDao) {
        this.reportQueryDao = Objects.requireNonNull(reportQueryDao, "reportQueryDao");
    }

    @Override
    public String getReportTitle() {
        return "Registered Products Report";
    }

    @Override
    public List<String> getColumnHeaders() {
        return HEADERS;
    }

    @Override
    public ReportTableData generate(ReportFilter filter) {
        ReportFilter.normalize(filter);
        List<ProductReportRow> data = reportQueryDao.fetchProductReport();

        long totalUnits = 0L;
        long totalVoided = 0L;
        MoneySantim totalRevenue = MoneySantim.ZERO;

        List<List<String>> rows = new ArrayList<>(data.size());
        for (ProductReportRow row : data) {
            totalUnits = Math.addExact(totalUnits, row.recordedUnitsSold());
            totalVoided = Math.addExact(totalVoided, row.voidedCount());
            totalRevenue = totalRevenue.add(row.recordedRevenue());

            rows.add(List.of(
                    row.productSku(),
                    row.productName(),
                    row.artisanName(),
                    row.categoryName(),
                    row.status().name(),
                    row.passportCode() != null ? row.passportCode() : "",
                    row.identityStatus() != null ? row.identityStatus().name() : "",
                    Long.toString(row.recordedUnitsSold()),
                    row.recordedRevenue().toEtbFormatted(),
                    Long.toString(row.voidedCount())
            ));
        }

        List<String> summary = List.of(
                "Total Products: " + data.size(),
                "Total Recorded Units Sold: " + totalUnits,
                "Total Recorded Revenue: " + totalRevenue.toEtbFormatted(),
                "Total Voided Sales Entries: " + totalVoided,
                ALL_TIME_SCOPE_NOTE
        );
        return new ReportTableData(getReportTitle(), HEADERS, rows, summary);
    }
}
