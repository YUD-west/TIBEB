package com.tibeb.persistence;

import com.tibeb.domain.Product;
import com.tibeb.domain.ProductStatus;

import java.util.List;
import java.util.Optional;

/**
 * Persistence operations for registered handmade products.
 */
public interface ProductDao extends Dao<Product, Long> {

    Product insert(Product product);

    void update(Product product);

    void updateStatus(long productId, ProductStatus status);

    void deleteById(long productId);

    Optional<Product> findBySku(String productSku);

    List<Product> findByArtisanId(long artisanId);
}
