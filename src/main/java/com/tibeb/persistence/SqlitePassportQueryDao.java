package com.tibeb.persistence;

import com.tibeb.domain.Artisan;
import com.tibeb.domain.ArtisanStory;
import com.tibeb.domain.CraftCategory;
import com.tibeb.domain.CraftOrigin;
import com.tibeb.domain.DigitalIdentity;
import com.tibeb.domain.Product;
import com.tibeb.domain.ProductPassportView;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

/**
 * SQLite JDBC implementation of PassportQueryDao (#7 Product Story Access).
 * Loads product, artisan, origin, category, identity, and all related stories consistently.
 */
public class SqlitePassportQueryDao implements PassportQueryDao {

    private final TransactionManager tx;

    public SqlitePassportQueryDao(TransactionManager tx) {
        this.tx = tx;
    }

    @Override
    public Optional<ProductPassportView> findByPassportCode(String passportCode) {
        if (passportCode == null || passportCode.trim().isEmpty()) {
            return Optional.empty();
        }
        String code = passportCode.trim();
        return tx.inReadOnly(conn -> {
            Optional<DigitalIdentity> identityOpt = JdbcSupport.queryOne(conn,
                    "SELECT * FROM digital_identities WHERE passport_code = ? COLLATE NOCASE",
                    ps -> ps.setString(1, code),
                    SqliteDigitalIdentityDao::mapRow);
            if (identityOpt.isEmpty()) {
                return Optional.empty();
            }
            return loadByProductId(conn, identityOpt.get().getProductId(), identityOpt.get());
        });
    }

    @Override
    public Optional<ProductPassportView> findByProductSku(String productSku) {
        if (productSku == null || productSku.trim().isEmpty()) {
            return Optional.empty();
        }
        String sku = productSku.trim();
        return tx.inReadOnly(conn -> {
            Optional<Product> productOpt = JdbcSupport.queryOne(conn,
                    "SELECT * FROM products WHERE product_sku = ? COLLATE NOCASE",
                    ps -> ps.setString(1, sku),
                    SqliteProductDao::mapRow);
            if (productOpt.isEmpty()) {
                return Optional.empty();
            }
            return loadForProduct(conn, productOpt.get());
        });
    }

    @Override
    public Optional<ProductPassportView> findByProductId(long productId) {
        return tx.inReadOnly(conn -> {
            Optional<Product> productOpt = JdbcSupport.queryOne(conn,
                    "SELECT * FROM products WHERE id = ?",
                    ps -> ps.setLong(1, productId),
                    SqliteProductDao::mapRow);
            if (productOpt.isEmpty()) {
                return Optional.empty();
            }
            return loadForProduct(conn, productOpt.get());
        });
    }

    private Optional<ProductPassportView> loadByProductId(Connection conn, long productId, DigitalIdentity identity)
            throws SQLException {
        Optional<Product> productOpt = JdbcSupport.queryOne(conn,
                "SELECT * FROM products WHERE id = ?",
                ps -> ps.setLong(1, productId),
                SqliteProductDao::mapRow);
        if (productOpt.isEmpty()) {
            return Optional.empty();
        }
        return assembleView(conn, productOpt.get(), identity);
    }

    private Optional<ProductPassportView> loadForProduct(Connection conn, Product product) throws SQLException {
        DigitalIdentity identity = JdbcSupport.queryOne(conn,
                "SELECT * FROM digital_identities WHERE product_id = ?",
                ps -> ps.setLong(1, product.getId()),
                SqliteDigitalIdentityDao::mapRow).orElse(null);
        return assembleView(conn, product, identity);
    }

    private Optional<ProductPassportView> assembleView(Connection conn, Product product, DigitalIdentity identity)
            throws SQLException {
        Artisan artisan = JdbcSupport.queryOne(conn,
                "SELECT * FROM artisans WHERE id = ?",
                ps -> ps.setLong(1, product.getArtisanId()),
                SqliteArtisanDao::mapRow).orElseThrow();
        CraftOrigin origin = JdbcSupport.queryOne(conn,
                """
                SELECT co.*, cc.name AS craft_category_name
                FROM craft_origins co
                JOIN craft_categories cc ON cc.id = co.craft_category_id
                WHERE co.id = ?
                """,
                ps -> ps.setLong(1, product.getOriginId()),
                SqliteCraftOriginDao::mapRow).orElseThrow();
        CraftCategory category = JdbcSupport.queryOne(conn,
                "SELECT * FROM craft_categories WHERE id = ?",
                ps -> ps.setLong(1, origin.getCraftCategoryId()),
                SqliteCraftCategoryDao::mapRow).orElseThrow();
        List<ArtisanStory> stories = JdbcSupport.queryList(conn,
                """
                SELECT * FROM artisan_stories
                WHERE product_id = ? OR (artisan_id = ? AND product_id IS NULL)
                ORDER BY CASE WHEN product_id = ? THEN 0 ELSE 1 END, updated_at DESC, id DESC
                """,
                ps -> {
                    ps.setLong(1, product.getId());
                    ps.setLong(2, artisan.getId());
                    ps.setLong(3, product.getId());
                },
                SqliteArtisanStoryDao::mapRow);
        return Optional.of(new ProductPassportView(product, artisan, origin, category, identity, stories));
    }
}
