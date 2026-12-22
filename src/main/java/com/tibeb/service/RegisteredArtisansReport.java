package com.tibeb.service;

import com.tibeb.domain.ArtisanReportRow;
import com.tibeb.domain.MoneySantim;
import com.tibeb.persistence.ReportQueryDao;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Intentionally all-time cumulative report summarizing registered artisans and recorded earnings.
 */
public class RegisteredArtisansReport implements ReportGenerator<ArtisanReportRow> {

    private static final List<String> HEADERS = List.of(
            "Artisan Code",
            "Full Name",
            "Region",
            "Craft Specialty",
            "Status",
            "Products",
            "Stories",
            "Recorded Sales",
            "Recorded Earnings (ETB)"
    );

    private final ReportQueryDao reportQueryDao;

    public RegisteredArtisansReport(ReportQueryDao reportQueryDao) {
        this.reportQueryDao = Objects.requireNonNull(reportQueryDao, "reportQueryDao");
    }

    @Override
    public String getReportTitle() {
        return "Registered Artisans Report";
    }

    @Override
    public List<String> getColumnHeaders() {
        return HEADERS;
    }

    @Override
    public ReportTableData generate(ReportFilter filter) {
        ReportFilter.normalize(filter);
        List<ArtisanReportRow> data = reportQueryDao.fetchArtisanReport();

        long totalProducts = 0L;
        long totalStories = 0L;
        long totalSales = 0L;
        MoneySantim totalEarnings = MoneySantim.ZERO;

        List<List<String>> rows = new ArrayList<>(data.size());
        for (ArtisanReportRow row : data) {
            totalProducts = Math.addExact(totalProducts, row.productCount());
            totalStories = Math.addExact(totalStories, row.storyCount());
            totalSales = Math.addExact(totalSales, row.recordedSalesCount());
            totalEarnings = totalEarnings.add(row.recordedArtisanEarnings());

            rows.add(List.of(
                    row.artisanCode(),
                    row.fullName(),
                    row.region(),
                    row.craftSpecialty(),
                    row.status().name(),
                    Long.toString(row.productCount()),
                    Long.toString(row.storyCount()),
                    Long.toString(row.recordedSalesCount()),
                    row.recordedArtisanEarnings().toEtbFormatted()
            ));
        }

        List<String> summary = List.of(
                "Total Artisans: " + data.size(),
                "Total Products: " + totalProducts,
                "Total Stories: " + totalStories,
                "Total Recorded Sales: " + totalSales,
                "Total Recorded Artisan Earnings: " + totalEarnings.toEtbFormatted(),
                ALL_TIME_SCOPE_NOTE
        );
        return new ReportTableData(getReportTitle(), HEADERS, rows, summary);
    }
}
