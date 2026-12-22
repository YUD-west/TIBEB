package com.tibeb.service;

import com.tibeb.domain.PersistenceException;
import com.tibeb.domain.ValidationException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;

/**
 * RFC-4180 CSV exporter with spreadsheet formula-injection neutralization across headers,
 * data rows, and summary lines (#10).
 */
public final class CsvReportExporter {

    private CsvReportExporter() {
    }

    public static String toCsv(ReportTableData report) {
        Objects.requireNonNull(report, "report");
        StringBuilder sb = new StringBuilder();
        appendRow(sb, report.headers());
        for (List<String> row : report.rows()) {
            appendRow(sb, row);
        }
        if (!report.summaryLines().isEmpty()) {
            sb.append("\r\n");
            for (String summaryLine : report.summaryLines()) {
                appendRow(sb, List.of(summaryLine));
            }
        }
        return sb.toString();
    }

    public static Path exportToFile(ReportTableData report, Path destinationFile) {
        Objects.requireNonNull(report, "report");
        if (destinationFile == null) {
            throw new ValidationException("Destination CSV path is required.");
        }
        Path normalized = destinationFile.toAbsolutePath().normalize();
        String csvContent = toCsv(report);
        try {
            Path parent = normalized.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.writeString(normalized, csvContent, StandardCharsets.UTF_8);
            return normalized;
        } catch (IOException ex) {
            throw new PersistenceException("Failed to export CSV report to " + normalized, ex);
        }
    }

    static String formatCell(String rawCell) {
        String value = rawCell == null ? "" : rawCell;
        String safe = neutralizeFormulaInjection(value);
        boolean needsQuotes = safe.indexOf(',') >= 0
                || safe.indexOf('"') >= 0
                || safe.indexOf('\n') >= 0
                || safe.indexOf('\r') >= 0;
        if (!needsQuotes) {
            return safe;
        }
        return "\"" + safe.replace("\"", "\"\"") + "\"";
    }

    static String neutralizeFormulaInjection(String value) {
        if (value.isEmpty()) {
            return value;
        }
        char first = value.charAt(0);
        if (first == '=' || first == '+' || first == '-' || first == '@' || first == '\t' || first == '\r') {
            return "'" + value;
        }
        return value;
    }

    private static void appendRow(StringBuilder sb, List<String> cells) {
        for (int i = 0; i < cells.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(formatCell(cells.get(i)));
        }
        sb.append("\r\n");
    }
}
