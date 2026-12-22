package com.tibeb.service;

import java.util.List;

/**
 * Polymorphic report generator contract for TIBEB Administrative Reports (#10).
 */
public interface ReportGenerator<T> {

    String ALL_TIME_SCOPE_NOTE =
            "Scope: All-Time Cumulative Registry Snapshot (date/sale-status filters apply only to Sales & Earnings Report)";

    String getReportTitle();

    List<String> getColumnHeaders();

    ReportTableData generate(ReportFilter filter);
}
