package com.tibeb.persistence;

import com.tibeb.domain.DistributionChannel;
import com.tibeb.domain.MoneySantim;
import com.tibeb.domain.PersistenceException;
import com.tibeb.domain.SaleLedgerView;
import com.tibeb.domain.SaleRecord;
import com.tibeb.domain.SaleRecordStatus;
import com.tibeb.domain.ValidationException;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * SQLite JDBC implementation of the append-only SaleRecordDao.
 */
public class SqliteSaleRecordDao implements SaleRecordDao {

    private final TransactionManager tx;

    public SqliteSaleRecordDao(TransactionManager tx) {
        this.tx = tx;
    }

    @Override
    public SaleRecord insert(SaleRecord sale) {
        sale.validate();
        if (sale.getRecordStatus() != SaleRecordStatus.RECORDED) {
            throw new ValidationException("New sales records must start with RECORDED status.");
        }
        Instant now = Instant.now();
        sale.setCreatedAt(now);
        sale.setUpdatedAt(now);
        String sql = """
                INSERT INTO sales_records (
                    sale_reference, product_id, quantity, unit_price_santim,
                    artisan_earning_santim, distribution_channel, destination_info,
                    sale_date, notes, record_status, void_reason, voided_at,
                    voided_by_admin_id, created_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'RECORDED', '', NULL, NULL, ?)
                """;
        long id = JdbcSupport.insertAndReturnId(tx, sql, ps -> {
            ps.setString(1, sale.getSaleReference());
            ps.setLong(2, sale.getProductId());
            ps.setInt(3, sale.getQuantity());
            ps.setLong(4, sale.getUnitPrice().getSantim());
            ps.setLong(5, sale.getArtisanEarning().getSantim());
            ps.setString(6, sale.getDistributionChannel().name());
            ps.setString(7, sale.getDestinationInfo());
            ps.setString(8, sale.getSaleDate().toString());
            ps.setString(9, sale.getNotes());
            ps.setString(10, now.toString());
        }, "Failed to record sale");
        sale.setId(id);
        return findById(id).orElse(sale);
    }

    @Override
    public void voidSale(long saleId, String voidReason, Instant voidedAt, long voidedByAdminId) {
        if (voidReason == null || voidReason.trim().isEmpty()) {
            throw new ValidationException("Void reason is required.");
        }
        if (voidedAt == null) {
            throw new ValidationException("Void timestamp is required.");
        }
        String sql = """
                UPDATE sales_records
                SET record_status = 'VOIDED',
                    void_reason = ?,
                    voided_at = ?,
                    voided_by_admin_id = ?
                WHERE id = ?
                """;
        int updated = JdbcSupport.executeUpdate(tx, sql, ps -> {
            ps.setString(1, voidReason.trim());
            ps.setString(2, voidedAt.toString());
            ps.setLong(3, voidedByAdminId);
            ps.setLong(4, saleId);
        }, "Failed to void sales record");
        if (updated == 0) {
            throw new PersistenceException("Sales record not found with id=" + saleId);
        }
    }

    @Override
    public Optional<SaleRecord> findById(Long id) {
        return JdbcSupport.queryOne(tx,
                "SELECT * FROM sales_records WHERE id = ?",
                ps -> ps.setLong(1, id),
                SqliteSaleRecordDao::mapRow);
    }

    @Override
    public Optional<SaleRecord> findByReference(String saleReference) {
        return JdbcSupport.queryOne(tx,
                "SELECT * FROM sales_records WHERE sale_reference = ? COLLATE NOCASE",
                ps -> ps.setString(1, saleReference == null ? "" : saleReference.trim()),
                SqliteSaleRecordDao::mapRow);
    }

    @Override
    public List<SaleRecord> findAll() {
        return JdbcSupport.queryList(tx,
                "SELECT * FROM sales_records ORDER BY sale_date DESC, id DESC",
                null,
                SqliteSaleRecordDao::mapRow);
    }

    @Override
    public List<SaleLedgerView> findLedgerViews(SaleRecordStatus statusFilter) {
        StringBuilder sql = new StringBuilder("""
                SELECT sr.*,
                       p.product_sku, p.name AS product_name,
                       a.id AS artisan_id, a.full_name AS artisan_name,
                       adm.username AS voided_by_username
                FROM sales_records sr
                JOIN products p ON p.id = sr.product_id
                JOIN artisans a ON a.id = p.artisan_id
                LEFT JOIN administrators adm ON adm.id = sr.voided_by_admin_id
                """);
        if (statusFilter != null) {
            sql.append(" WHERE sr.record_status = ? ");
        }
        sql.append(" ORDER BY sr.sale_date DESC, sr.id DESC");
        return JdbcSupport.queryList(tx, sql.toString(),
                statusFilter == null ? null : ps -> ps.setString(1, statusFilter.name()),
                SqliteSaleRecordDao::mapLedgerRow);
    }

    static SaleRecord mapRow(ResultSet rs) throws SQLException {
        return new SaleRecord(
                rs.getLong("id"),
                rs.getString("sale_reference"),
                rs.getLong("product_id"),
                rs.getInt("quantity"),
                MoneySantim.ofBoundedUnitPriceSantim(rs.getLong("unit_price_santim")),
                MoneySantim.ofSantim(rs.getLong("total_amount_santim")),
                MoneySantim.ofSantim(rs.getLong("artisan_earning_santim")),
                DistributionChannel.valueOf(rs.getString("distribution_channel")),
                rs.getString("destination_info"),
                LocalDate.parse(rs.getString("sale_date")),
                rs.getString("notes"),
                SaleRecordStatus.valueOf(rs.getString("record_status")),
                rs.getString("void_reason"),
                JdbcSupport.getNullableInstant(rs, "voided_at"),
                JdbcSupport.getNullableLong(rs, "voided_by_admin_id"),
                JdbcSupport.getInstant(rs, "created_at")
        );
    }

    private static SaleLedgerView mapLedgerRow(ResultSet rs) throws SQLException {
        return new SaleLedgerView(
                rs.getLong("id"),
                rs.getString("sale_reference"),
                rs.getLong("product_id"),
                rs.getString("product_sku"),
                rs.getString("product_name"),
                rs.getLong("artisan_id"),
                rs.getString("artisan_name"),
                rs.getInt("quantity"),
                MoneySantim.ofBoundedUnitPriceSantim(rs.getLong("unit_price_santim")),
                MoneySantim.ofSantim(rs.getLong("total_amount_santim")),
                MoneySantim.ofSantim(rs.getLong("artisan_earning_santim")),
                DistributionChannel.valueOf(rs.getString("distribution_channel")),
                rs.getString("destination_info"),
                LocalDate.parse(rs.getString("sale_date")),
                rs.getString("notes"),
                SaleRecordStatus.valueOf(rs.getString("record_status")),
                rs.getString("void_reason"),
                JdbcSupport.getNullableInstant(rs, "voided_at"),
                rs.getString("voided_by_username"),
                JdbcSupport.getInstant(rs, "created_at")
        );
    }
}
