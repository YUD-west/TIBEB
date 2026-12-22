package com.tibeb.persistence;

import com.tibeb.domain.ArtisanReportRow;
import com.tibeb.domain.CategoryReportRow;
import com.tibeb.domain.ProductReportRow;
import com.tibeb.domain.SalesAuditSummary;

import java.util.List;

/**
 * Read-only aggregate query interface for Functionality #10 (Administrative Reports).
 */
public interface ReportQueryDao {

    List<ArtisanReportRow> fetchArtisanReport();

    List<ProductReportRow> fetchProductReport();

    List<CategoryReportRow> fetchCategoryReport();

    SalesAuditSummary fetchSalesAuditSummary();
}
