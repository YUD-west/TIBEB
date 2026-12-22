package com.tibeb.service;

import com.tibeb.domain.ProductPassportView;
import com.tibeb.persistence.PassportQueryDao;

import java.util.Objects;
import java.util.Optional;

/**
 * Visitor- and Admin-accessible read-only lookup for product craft stories and passports (#7).
 */
public class ProductStoryAccessService {

    private final PassportQueryDao passportQueryDao;

    public ProductStoryAccessService(PassportQueryDao passportQueryDao) {
        this.passportQueryDao = Objects.requireNonNull(passportQueryDao, "passportQueryDao");
    }

    public Optional<ProductPassportView> findByPassportCode(String passportCode) {
        if (passportCode == null || passportCode.trim().isEmpty()) {
            return Optional.empty();
        }
        return passportQueryDao.findByPassportCode(passportCode.trim());
    }

    public Optional<ProductPassportView> findByProductSku(String productSku) {
        if (productSku == null || productSku.trim().isEmpty()) {
            return Optional.empty();
        }
        return passportQueryDao.findByProductSku(productSku.trim());
    }

    public Optional<ProductPassportView> findByProductId(long productId) {
        long validProductId = ValidationSupport.requirePositiveId(productId, "Product ID");
        return passportQueryDao.findByProductId(validProductId);
    }
}
