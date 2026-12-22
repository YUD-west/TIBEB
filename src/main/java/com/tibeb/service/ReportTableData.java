package com.tibeb.service;

import java.util.List;
import java.util.Objects;

/**
 * Immutable tabular report output model shared across all ReportGenerator implementations and CSV export.
 */
public record ReportTableData(
        String title,
        List<String> headers,
        List<List<String>> rows,
        List<String> summaryLines
) {

    public ReportTableData {
        title = Objects.requireNonNull(title, "title");
        headers = headers == null ? List.of() : List.copyOf(headers);
        rows = rows == null ? List.of() : rows.stream().map(List::copyOf).toList();
        summaryLines = summaryLines == null ? List.of() : List.copyOf(summaryLines);
    }
}
