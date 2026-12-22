package com.tibeb.persistence;

import com.tibeb.domain.CatalogueFilter;
import com.tibeb.domain.CatalogueItemView;
import com.tibeb.domain.IdentityStatus;
import com.tibeb.domain.MoneySantim;
import com.tibeb.domain.ProductStatus;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/**
 * SQLite JDBC implementation of CatalogueQueryDao (#8 Product Catalogue & Search).
 */
public class SqliteCatalogueQueryDao implements CatalogueQueryDao {

    private final TransactionManager tx;

    public SqliteCatalogueQueryDao(TransactionManager tx) {
        this.tx = tx;
    }

    @Override
    public List<CatalogueItemView> search(CatalogueFilter filter) {
        CatalogueFilter effective = filter == null ? CatalogueFilter.empty() : filter;
        StringBuilder sql = new StringBuilder("""
                SELECT p.id AS product_id, p.product_sku, p.name AS product_name, p.materials,
                       p.unit_price_santim, p.status AS product_status,
                       a.id AS artisan_id, a.artisan_code, a.full_name AS artisan_name, a.region AS artisan_region,
                       co.id AS origin_id, co.origin_name, co.region AS origin_region,
                       cc.id AS craft_category_id, cc.name AS craft_category_name,
                       di.passport_code, di.status AS identity_status
                FROM products p
                JOIN artisans a ON a.id = p.artisan_id
                JOIN craft_origins co ON co.id = p.origin_id
                JOIN craft_categories cc ON cc.id = co.craft_category_id
                LEFT JOIN digital_identities di ON di.product_id = p.id
                WHERE 1 = 1
                """);
        List<Object> params = new ArrayList<>();

        if (effective.keyword() != null && !effective.keyword().trim().isEmpty()) {
            String like = "%" + escapeLike(effective.keyword().trim()) + "%";
            sql.append("""
                     AND (p.name LIKE ? ESCAPE '\\' COLLATE NOCASE
                          OR p.product_sku LIKE ? ESCAPE '\\' COLLATE NOCASE
                          OR p.materials LIKE ? ESCAPE '\\' COLLATE NOCASE
                          OR a.full_name LIKE ? ESCAPE '\\' COLLATE NOCASE
                          OR co.origin_name LIKE ? ESCAPE '\\' COLLATE NOCASE
                          OR cc.name LIKE ? ESCAPE '\\' COLLATE NOCASE
                          OR COALESCE(di.passport_code, '') LIKE ? ESCAPE '\\' COLLATE NOCASE)
                    """);
            for (int i = 0; i < 7; i++) {
                params.add(like);
            }
        }
        if (effective.craftCategoryId() != null) {
            sql.append(" AND cc.id = ?");
            params.add(effective.craftCategoryId());
        }
        if (effective.originId() != null) {
            sql.append(" AND co.id = ?");
            params.add(effective.originId());
        }
        if (effective.region() != null && !effective.region().trim().isEmpty()) {
            sql.append(" AND (co.region = ? COLLATE NOCASE OR a.region = ? COLLATE NOCASE)");
            String reg = effective.region().trim();
            params.add(reg);
            params.add(reg);
        }
        if (effective.artisanId() != null) {
            sql.append(" AND a.id = ?");
            params.add(effective.artisanId());
        }
        if (effective.status() != null) {
            sql.append(" AND p.status = ?");
            params.add(effective.status().name());
        }

        sql.append(" ORDER BY p.name COLLATE NOCASE ASC, p.id ASC");

        return JdbcSupport.queryList(tx, sql.toString(), ps -> {
            for (int i = 0; i < params.size(); i++) {
                Object val = params.get(i);
                if (val instanceof Long l) {
                    ps.setLong(i + 1, l);
                } else {
                    ps.setString(i + 1, val.toString());
                }
            }
        }, SqliteCatalogueQueryDao::mapRow);
    }

    private static String escapeLike(String raw) {
        return raw.replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
    }

    private static CatalogueItemView mapRow(ResultSet rs) throws SQLException {
        String idStatusStr = rs.getString("identity_status");
        return new CatalogueItemView(
                rs.getLong("product_id"),
                rs.getString("product_sku"),
                rs.getString("product_name"),
                rs.getString("materials"),
                MoneySantim.ofBoundedUnitPriceSantim(rs.getLong("unit_price_santim")),
                ProductStatus.valueOf(rs.getString("product_status")),
                rs.getLong("artisan_id"),
                rs.getString("artisan_code"),
                rs.getString("artisan_name"),
                rs.getString("artisan_region"),
                rs.getLong("origin_id"),
                rs.getString("origin_name"),
                rs.getString("origin_region"),
                rs.getLong("craft_category_id"),
                rs.getString("craft_category_name"),
                rs.getString("passport_code"),
                idStatusStr == null ? null : IdentityStatus.valueOf(idStatusStr)
        );
    }
}
