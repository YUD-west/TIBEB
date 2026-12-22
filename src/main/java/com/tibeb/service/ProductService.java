package com.tibeb.service;

import com.tibeb.domain.Artisan;
import com.tibeb.domain.CraftCategory;
import com.tibeb.domain.CraftOrigin;
import com.tibeb.domain.DuplicateOrConflictException;
import com.tibeb.domain.Product;
import com.tibeb.domain.ProductStatus;
import com.tibeb.domain.ValidationException;
import com.tibeb.persistence.ArtisanDao;
import com.tibeb.persistence.CraftCategoryDao;
import com.tibeb.persistence.CraftOriginDao;
import com.tibeb.persistence.ProductDao;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Admin-enforced service for Product registration, Option A ownership, and lifecycle management (#2).
 */
public class ProductService {

    private static final String CODE_PREFIX = "SKU";

    private final ProductDao productDao;
    private final ArtisanDao artisanDao;
    private final CraftOriginDao craftOriginDao;
    private final CraftCategoryDao craftCategoryDao;
    private final AuthService authService;
    private final Clock clock;

    public ProductService(ProductDao productDao,
                          ArtisanDao artisanDao,
                          CraftOriginDao craftOriginDao,
                          CraftCategoryDao craftCategoryDao,
                          AuthService authService) {
        this(productDao, artisanDao, craftOriginDao, craftCategoryDao, authService, Clock.systemDefaultZone());
    }

    ProductService(ProductDao productDao,
                   ArtisanDao artisanDao,
                   CraftOriginDao craftOriginDao,
                   CraftCategoryDao craftCategoryDao,
                   AuthService authService,
                   Clock clock) {
        this.productDao = Objects.requireNonNull(productDao, "productDao");
        this.artisanDao = Objects.requireNonNull(artisanDao, "artisanDao");
        this.craftOriginDao = Objects.requireNonNull(craftOriginDao, "craftOriginDao");
        this.craftCategoryDao = Objects.requireNonNull(craftCategoryDao, "craftCategoryDao");
        this.authService = Objects.requireNonNull(authService, "authService");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public String suggestNextProductSku() {
        authService.requireAuthenticatedAdmin();
        int year = LocalDate.now(clock).getYear();
        List<String> existingSkus = productDao.findAll().stream()
                .map(Product::getProductSku)
                .toList();
        return CodeGenerationSupport.suggestNextCode(CODE_PREFIX, year, existingSkus);
    }

    public Product registerProduct(Product product) {
        authService.requireAuthenticatedAdmin();
        Objects.requireNonNull(product, "product");
        long artisanId = ValidationSupport.requirePositiveId(product.getArtisanId(), "Artisan ID");
        long originId = ValidationSupport.requirePositiveId(product.getOriginId(), "Craft origin ID");

        requireActiveArtisan(artisanId);
        requireActiveOriginAndCategory(originId);

        int year = LocalDate.now(clock).getYear();
        return CodeGenerationSupport.insertWithCollisionRetry(
                product.getProductSku(),
                CODE_PREFIX,
                year,
                () -> productDao.findAll().stream().map(Product::getProductSku).toList(),
                sku -> productDao.findBySku(sku).isPresent(),
                sku -> {
                    Product copy = new Product(
                            null, sku, product.getName(), artisanId, originId,
                            product.getMaterials(), product.getDescription(), product.getUnitPrice(),
                            product.getStatus() != null ? product.getStatus() : ProductStatus.ACTIVE,
                            null, null);
                    copy.validate();
                    return productDao.insert(copy);
                });
    }

    /**
     * Updates product details while enforcing Option A artisan_id immutability and active references
     * whenever artisanId or originId changes. Editing unrelated fields on products whose unchanged
     * historical references were later archived remains permitted, subject to schema triggers.
     */
    public Product updateProduct(Product product) {
        authService.requireAuthenticatedAdmin();
        Objects.requireNonNull(product, "product");
        long validId = ValidationSupport.requirePositiveId(product.getId(), "Product ID");
        long artisanId = ValidationSupport.requirePositiveId(product.getArtisanId(), "Artisan ID");
        long originId = ValidationSupport.requirePositiveId(product.getOriginId(), "Craft origin ID");

        Product existing = productDao.findById(validId)
                .orElseThrow(() -> new ValidationException("Product not found with id=" + validId));

        if (!existing.getArtisanId().equals(artisanId)) {
            requireActiveArtisan(artisanId);
        }
        if (!existing.getOriginId().equals(originId)) {
            requireActiveOriginAndCategory(originId);
        }

        product.validate();
        productDao.update(product);
        return productDao.findById(validId)
                .orElseThrow(() -> new ValidationException("Product not found with id=" + validId));
    }

    public Product updateProductStatus(long productId, ProductStatus status) {
        authService.requireAuthenticatedAdmin();
        long validId = ValidationSupport.requirePositiveId(productId, "Product ID");
        Objects.requireNonNull(status, "status");
        productDao.findById(validId)
                .orElseThrow(() -> new ValidationException("Product not found with id=" + validId));
        productDao.updateStatus(validId, status);
        return productDao.findById(validId)
                .orElseThrow(() -> new ValidationException("Product not found with id=" + validId));
    }

    public void deleteProduct(long productId) {
        authService.requireAuthenticatedAdmin();
        long validId = ValidationSupport.requirePositiveId(productId, "Product ID");
        productDao.findById(validId)
                .orElseThrow(() -> new ValidationException("Product not found with id=" + validId));
        productDao.deleteById(validId);
    }

    public Optional<Product> findById(long productId) {
        authService.requireAuthenticatedAdmin();
        long validId = ValidationSupport.requirePositiveId(productId, "Product ID");
        return productDao.findById(validId);
    }

    public List<Product> findAll() {
        authService.requireAuthenticatedAdmin();
        return productDao.findAll();
    }

    public List<Product> findByArtisanId(long artisanId) {
        authService.requireAuthenticatedAdmin();
        long validId = ValidationSupport.requirePositiveId(artisanId, "Artisan ID");
        return productDao.findByArtisanId(validId);
    }

    private void requireActiveArtisan(long artisanId) {
        Artisan artisan = artisanDao.findById(artisanId)
                .orElseThrow(() -> new ValidationException("Artisan not found with id=" + artisanId));
        if (!artisan.isActive()) {
            throw new DuplicateOrConflictException(
                    "Cannot assign product to ARCHIVED artisan: " + artisan.getFullName());
        }
    }

    private void requireActiveOriginAndCategory(long originId) {
        CraftOrigin origin = craftOriginDao.findById(originId)
                .orElseThrow(() -> new ValidationException("Craft origin not found with id=" + originId));
        if (!origin.isActive()) {
            throw new DuplicateOrConflictException(
                    "Cannot assign product to ARCHIVED craft origin: " + origin.getOriginName());
        }
        CraftCategory category = craftCategoryDao.findById(origin.getCraftCategoryId())
                .orElseThrow(() -> new ValidationException(
                        "Parent craft category not found with id=" + origin.getCraftCategoryId()));
        if (!category.isActive()) {
            throw new DuplicateOrConflictException(
                    "Cannot assign product to craft origin under ARCHIVED category: " + category.getName());
        }
    }
}
