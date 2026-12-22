package com.tibeb.service;

import com.tibeb.domain.SaleRecordStatus;
import com.tibeb.domain.ValidationException;

import java.time.LocalDate;

/**
 * Filter criteria passed to polymorphic ReportGenerator implementations (#10).
 */
public record ReportFilter(
        LocalDate fromDate,
        LocalDate toDate,
        SaleRecordStatus saleRecordStatus
) {

    public ReportFilter {
        if (fromDate != null && toDate != null && fromDate.isAfter(toDate)) {
            throw new ValidationException("Report start date cannot be after end date.");
        }
    }

    public static ReportFilter all() {
        return new ReportFilter(null, null, null);
    }

    public static ReportFilter normalize(ReportFilter filter) {
        return filter == null ? all() : filter;
    }
}
