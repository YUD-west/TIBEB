package com.tibeb.service;

import com.tibeb.domain.CategoryReportRow;
import com.tibeb.domain.MoneySantim;
import com.tibeb.persistence.ReportQueryDao;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Intentionally all-time cumulative report summarizing craft categories, origins, products, and revenue.
 */
public class CraftCategoriesReport implements ReportGenerator<CategoryReportRow> {

    private static final List<String> HEADERS = List.of(
            "Category Name",
            "Status",
            "Origins",
            "Products",
            "Recorded Sales",
            "Recorded Total (ETB)"
    );

    private final ReportQueryDao reportQueryDao;

    public CraftCategoriesReport(ReportQueryDao reportQueryDao) {
        this.reportQueryDao = Objects.requireNonNull(reportQueryDao, "reportQueryDao");
    }

    @Override
    public String getReportTitle() {
        return "Craft Categories Report";
    }

    @Override
    public List<String> getColumnHeaders() {
        return HEADERS;
    }

    @Override
    public ReportTableData generate(ReportFilter filter) {
        ReportFilter.normalize(filter);
        List<CategoryReportRow> data = reportQueryDao.fetchCategoryReport();

        long totalOrigins = 0L;
        long totalProducts = 0L;
        long totalSales = 0L;
        MoneySantim totalRevenue = MoneySantim.ZERO;

        List<List<String>> rows = new ArrayList<>(data.size());
        for (CategoryReportRow row : data) {
            totalOrigins = Math.addExact(totalOrigins, row.originCount());
            totalProducts = Math.addExact(totalProducts, row.productCount());
            totalSales = Math.addExact(totalSales, row.recordedSalesCount());
            totalRevenue = totalRevenue.add(row.recordedTotalAmount());

            rows.add(List.of(
                    row.categoryName(),
                    row.status().name(),
                    Long.toString(row.originCount()),
                    Long.toString(row.productCount()),
                    Long.toString(row.recordedSalesCount()),
                    row.recordedTotalAmount().toEtbFormatted()
            ));
        }

        List<String> summary = List.of(
                "Total Categories: " + data.size(),
                "Total Origins: " + totalOrigins,
                "Total Products: " + totalProducts,
                "Total Recorded Sales: " + totalSales,
                "Total Recorded Sales Revenue: " + totalRevenue.toEtbFormatted(),
                ALL_TIME_SCOPE_NOTE
        );
        return new ReportTableData(getReportTitle(), HEADERS, rows, summary);
    }
}
