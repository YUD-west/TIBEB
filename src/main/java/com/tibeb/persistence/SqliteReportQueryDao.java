package com.tibeb.persistence;

import com.tibeb.domain.ArchivalStatus;
import com.tibeb.domain.ArtisanReportRow;
import com.tibeb.domain.CategoryReportRow;
import com.tibeb.domain.IdentityStatus;
import com.tibeb.domain.MoneySantim;
import com.tibeb.domain.ProductReportRow;
import com.tibeb.domain.ProductStatus;
import com.tibeb.domain.SalesAuditSummary;

import java.util.List;

/**
 * SQLite JDBC implementation of ReportQueryDao (#10 Administrative Reports).
 * Explicitly includes voided-sales audit metrics alongside recorded totals.
 */
public class SqliteReportQueryDao implements ReportQueryDao {

    private final TransactionManager tx;

    public SqliteReportQueryDao(TransactionManager tx) {
        this.tx = tx;
    }

    @Override
    public List<ArtisanReportRow> fetchArtisanReport() {
        String sql = """
                SELECT a.id AS artisan_id, a.artisan_code, a.full_name, a.region,
                       a.craft_specialty, a.status,
                       (SELECT COUNT(*) FROM products p WHERE p.artisan_id = a.id) AS product_count,
                       (SELECT COUNT(*) FROM artisan_stories st WHERE st.artisan_id = a.id) AS story_count,
                       (SELECT COUNT(*) FROM sales_records sr
                        JOIN products p ON p.id = sr.product_id
                        WHERE p.artisan_id = a.id AND sr.record_status = 'RECORDED') AS recorded_sales_count,
                       (SELECT COALESCE(SUM(sr.artisan_earning_santim), 0) FROM sales_records sr
                        JOIN products p ON p.id = sr.product_id
                        WHERE p.artisan_id = a.id AND sr.record_status = 'RECORDED') AS recorded_earnings_santim
                FROM artisans a
                ORDER BY a.full_name COLLATE NOCASE ASC, a.id ASC
                """;
        return JdbcSupport.queryList(tx, sql, null, rs -> new ArtisanReportRow(
                rs.getLong("artisan_id"),
                rs.getString("artisan_code"),
                rs.getString("full_name"),
                rs.getString("region"),
                rs.getString("craft_specialty"),
                ArchivalStatus.valueOf(rs.getString("status")),
                rs.getLong("product_count"),
                rs.getLong("story_count"),
                rs.getLong("recorded_sales_count"),
                MoneySantim.ofSantim(rs.getLong("recorded_earnings_santim"))
        ));
    }

    @Override
    public List<ProductReportRow> fetchProductReport() {
        String sql = """
                SELECT p.id AS product_id, p.product_sku, p.name AS product_name,
                       a.full_name AS artisan_name, cc.name AS category_name, p.status,
                       di.passport_code, di.status AS identity_status,
                       (SELECT COALESCE(SUM(sr.quantity), 0) FROM sales_records sr
                        WHERE sr.product_id = p.id AND sr.record_status = 'RECORDED') AS recorded_units,
                       (SELECT COALESCE(SUM(sr.total_amount_santim), 0) FROM sales_records sr
                        WHERE sr.product_id = p.id AND sr.record_status = 'RECORDED') AS recorded_revenue,
                       (SELECT COUNT(*) FROM sales_records sr
                        WHERE sr.product_id = p.id AND sr.record_status = 'VOIDED') AS voided_count
                FROM products p
                JOIN artisans a ON a.id = p.artisan_id
                JOIN craft_origins co ON co.id = p.origin_id
                JOIN craft_categories cc ON cc.id = co.craft_category_id
                LEFT JOIN digital_identities di ON di.product_id = p.id
                ORDER BY p.name COLLATE NOCASE ASC, p.id ASC
                """;
        return JdbcSupport.queryList(tx, sql, null, rs -> {
            String idStatus = rs.getString("identity_status");
            return new ProductReportRow(
                    rs.getLong("product_id"),
                    rs.getString("product_sku"),
                    rs.getString("product_name"),
                    rs.getString("artisan_name"),
                    rs.getString("category_name"),
                    ProductStatus.valueOf(rs.getString("status")),
                    rs.getString("passport_code"),
                    idStatus == null ? null : IdentityStatus.valueOf(idStatus),
                    rs.getLong("recorded_units"),
                    MoneySantim.ofSantim(rs.getLong("recorded_revenue")),
                    rs.getLong("voided_count")
            );
        });
    }

    @Override
    public List<CategoryReportRow> fetchCategoryReport() {
        String sql = """
                SELECT cc.id AS category_id, cc.name AS category_name, cc.status,
                       (SELECT COUNT(*) FROM craft_origins co WHERE co.craft_category_id = cc.id) AS origin_count,
                       (SELECT COUNT(*) FROM products p
                        JOIN craft_origins co ON co.id = p.origin_id
                        WHERE co.craft_category_id = cc.id) AS product_count,
                       (SELECT COUNT(*) FROM sales_records sr
                        JOIN products p ON p.id = sr.product_id
                        JOIN craft_origins co ON co.id = p.origin_id
                        WHERE co.craft_category_id = cc.id AND sr.record_status = 'RECORDED') AS recorded_sales_count,
                       (SELECT COALESCE(SUM(sr.total_amount_santim), 0) FROM sales_records sr
                        JOIN products p ON p.id = sr.product_id
                        JOIN craft_origins co ON co.id = p.origin_id
                        WHERE co.craft_category_id = cc.id AND sr.record_status = 'RECORDED') AS recorded_total_santim
                FROM craft_categories cc
                ORDER BY cc.name COLLATE NOCASE ASC, cc.id ASC
                """;
        return JdbcSupport.queryList(tx, sql, null, rs -> new CategoryReportRow(
                rs.getLong("category_id"),
                rs.getString("category_name"),
                ArchivalStatus.valueOf(rs.getString("status")),
                rs.getLong("origin_count"),
                rs.getLong("product_count"),
                rs.getLong("recorded_sales_count"),
                MoneySantim.ofSantim(rs.getLong("recorded_total_santim"))
        ));
    }

    @Override
    public SalesAuditSummary fetchSalesAuditSummary() {
        String sql = """
                SELECT
                    COALESCE(SUM(CASE WHEN record_status = 'RECORDED' THEN 1 ELSE 0 END), 0) AS recorded_count,
                    COALESCE(SUM(CASE WHEN record_status = 'RECORDED' THEN quantity ELSE 0 END), 0) AS recorded_units,
                    COALESCE(SUM(CASE WHEN record_status = 'RECORDED' THEN total_amount_santim ELSE 0 END), 0) AS recorded_total,
                    COALESCE(SUM(CASE WHEN record_status = 'RECORDED' THEN artisan_earning_santim ELSE 0 END), 0) AS recorded_earnings,
                    COALESCE(SUM(CASE WHEN record_status = 'VOIDED' THEN 1 ELSE 0 END), 0) AS voided_count,
                    COALESCE(SUM(CASE WHEN record_status = 'VOIDED' THEN quantity ELSE 0 END), 0) AS voided_units,
                    COALESCE(SUM(CASE WHEN record_status = 'VOIDED' THEN total_amount_santim ELSE 0 END), 0) AS voided_total
                FROM sales_records
                """;
        return JdbcSupport.queryOne(tx, sql, null, rs -> new SalesAuditSummary(
                rs.getLong("recorded_count"),
                rs.getLong("recorded_units"),
                MoneySantim.ofSantim(rs.getLong("recorded_total")),
                MoneySantim.ofSantim(rs.getLong("recorded_earnings")),
                rs.getLong("voided_count"),
                rs.getLong("voided_units"),
                MoneySantim.ofSantim(rs.getLong("voided_total"))
        )).orElse(new SalesAuditSummary(0, 0, MoneySantim.ZERO, MoneySantim.ZERO, 0, 0, MoneySantim.ZERO));
    }
}
