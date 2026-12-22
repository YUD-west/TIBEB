package com.tibeb.service;

import com.tibeb.persistence.ReportQueryDao;
import com.tibeb.persistence.SaleRecordDao;

import java.nio.file.Path;
import java.util.List;
import java.util.Objects;

/**
 * Admin-enforced facade dispatching uniformly across the four polymorphic ReportGenerator
 * implementations and exporting tabular results via CsvReportExporter (#10).
 */
public class ReportService {

    private final List<ReportGenerator<?>> generators;
    private final AuthService authService;

    public ReportService(ReportQueryDao reportQueryDao, SaleRecordDao saleRecordDao, AuthService authService) {
        Objects.requireNonNull(reportQueryDao, "reportQueryDao");
        Objects.requireNonNull(saleRecordDao, "saleRecordDao");
        this.authService = Objects.requireNonNull(authService, "authService");
        this.generators = List.of(
                new RegisteredArtisansReport(reportQueryDao),
                new RegisteredProductsReport(reportQueryDao),
                new CraftCategoriesReport(reportQueryDao),
                new SalesAndEarningsReport(saleRecordDao)
        );
    }

    public List<ReportGenerator<?>> getGenerators() {
        authService.requireAuthenticatedAdmin();
        return generators;
    }

    public ReportTableData generateReport(ReportGenerator<?> generator, ReportFilter filter) {
        authService.requireAuthenticatedAdmin();
        Objects.requireNonNull(generator, "generator");
        return generator.generate(ReportFilter.normalize(filter));
    }

    public Path exportCsv(ReportGenerator<?> generator, ReportFilter filter, Path destinationFile) {
        authService.requireAuthenticatedAdmin();
        ReportTableData table = generateReport(generator, filter);
        return CsvReportExporter.exportToFile(table, destinationFile);
    }

    public Path exportCsv(ReportTableData reportTable, Path destinationFile) {
        authService.requireAuthenticatedAdmin();
        return CsvReportExporter.exportToFile(reportTable, destinationFile);
    }
}
