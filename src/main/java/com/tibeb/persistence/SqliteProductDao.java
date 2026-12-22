package com.tibeb.persistence;

import com.tibeb.domain.MoneySantim;
import com.tibeb.domain.PersistenceException;
import com.tibeb.domain.Product;
import com.tibeb.domain.ProductStatus;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * SQLite JDBC implementation of ProductDao.
 */
public class SqliteProductDao implements ProductDao {

    private final TransactionManager tx;

    public SqliteProductDao(TransactionManager tx) {
        this.tx = tx;
    }

    @Override
    public Product insert(Product product) {
        product.validate();
        Instant now = Instant.now();
        product.setCreatedAt(now);
        product.setUpdatedAt(now);
        String sql = """
                INSERT INTO products (
                    product_sku, name, artisan_id, origin_id, materials,
                    description, unit_price_santim, status, created_at, updated_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """;
        long id = JdbcSupport.insertAndReturnId(tx, sql, ps -> {
            ps.setString(1, product.getProductSku());
            ps.setString(2, product.getName());
            ps.setLong(3, product.getArtisanId());
            ps.setLong(4, product.getOriginId());
            ps.setString(5, product.getMaterials());
            ps.setString(6, product.getDescription());
            ps.setLong(7, product.getUnitPrice().getSantim());
            ps.setString(8, product.getStatus().name());
            ps.setString(9, now.toString());
            ps.setString(10, now.toString());
        }, "Failed to register product");
        product.setId(id);
        return product;
    }

    @Override
    public void update(Product product) {
        if (product.getId() == null) {
            throw new PersistenceException("Cannot update product without id.");
        }
        product.validate();
        Instant now = Instant.now();
        product.setUpdatedAt(now);
        String sql = """
                UPDATE products SET
                    product_sku = ?, name = ?, artisan_id = ?, origin_id = ?,
                    materials = ?, description = ?, unit_price_santim = ?,
                    status = ?, updated_at = ?
                WHERE id = ?
                """;
        int updated = JdbcSupport.executeUpdate(tx, sql, ps -> {
            ps.setString(1, product.getProductSku());
            ps.setString(2, product.getName());
            ps.setLong(3, product.getArtisanId());
            ps.setLong(4, product.getOriginId());
            ps.setString(5, product.getMaterials());
            ps.setString(6, product.getDescription());
            ps.setLong(7, product.getUnitPrice().getSantim());
            ps.setString(8, product.getStatus().name());
            ps.setString(9, now.toString());
            ps.setLong(10, product.getId());
        }, "Failed to update product");
        if (updated == 0) {
            throw new PersistenceException("Product not found with id=" + product.getId());
        }
    }

    @Override
    public void updateStatus(long productId, ProductStatus status) {
        int updated = JdbcSupport.executeUpdate(tx,
                "UPDATE products SET status = ?, updated_at = ? WHERE id = ?",
                ps -> {
                    ps.setString(1, status.name());
                    ps.setString(2, Instant.now().toString());
                    ps.setLong(3, productId);
                },
                "Failed to update product status");
        if (updated == 0) {
            throw new PersistenceException("Product not found with id=" + productId);
        }
    }

    @Override
    public void deleteById(long productId) {
        int deleted = JdbcSupport.executeUpdate(tx,
                "DELETE FROM products WHERE id = ?",
                ps -> ps.setLong(1, productId),
                "Failed to delete product");
        if (deleted == 0) {
            throw new PersistenceException("Product not found with id=" + productId);
        }
    }

    @Override
    public Optional<Product> findById(Long id) {
        return JdbcSupport.queryOne(tx,
                "SELECT * FROM products WHERE id = ?",
                ps -> ps.setLong(1, id),
                SqliteProductDao::mapRow);
    }

    @Override
    public Optional<Product> findBySku(String productSku) {
        return JdbcSupport.queryOne(tx,
                "SELECT * FROM products WHERE product_sku = ? COLLATE NOCASE",
                ps -> ps.setString(1, productSku == null ? "" : productSku.trim()),
                SqliteProductDao::mapRow);
    }

    @Override
    public List<Product> findByArtisanId(long artisanId) {
        return JdbcSupport.queryList(tx,
                "SELECT * FROM products WHERE artisan_id = ? ORDER BY name COLLATE NOCASE ASC",
                ps -> ps.setLong(1, artisanId),
                SqliteProductDao::mapRow);
    }

    @Override
    public List<Product> findAll() {
        return JdbcSupport.queryList(tx,
                "SELECT * FROM products ORDER BY name COLLATE NOCASE ASC, id ASC",
                null,
                SqliteProductDao::mapRow);
    }

    static Product mapRow(ResultSet rs) throws SQLException {
        return new Product(
                rs.getLong("id"),
                rs.getString("product_sku"),
                rs.getString("name"),
                rs.getLong("artisan_id"),
                rs.getLong("origin_id"),
                rs.getString("materials"),
                rs.getString("description"),
                MoneySantim.ofBoundedUnitPriceSantim(rs.getLong("unit_price_santim")),
                ProductStatus.valueOf(rs.getString("status")),
                JdbcSupport.getInstant(rs, "created_at"),
                JdbcSupport.getInstant(rs, "updated_at")
        );
    }
}
