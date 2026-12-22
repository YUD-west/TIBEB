package com.tibeb.persistence;

import com.tibeb.domain.ProductPassportView;

import java.util.Optional;

/**
 * Read-only query interface for Functionality #7 (Product Story Access).
 */
public interface PassportQueryDao {

    Optional<ProductPassportView> findByPassportCode(String passportCode);

    Optional<ProductPassportView> findByProductSku(String productSku);

    Optional<ProductPassportView> findByProductId(long productId);
}
