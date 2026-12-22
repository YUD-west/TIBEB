package com.tibeb.domain;

import java.time.Instant;
import java.util.Objects;

/**
 * Handmade craft product registered to an Artisan and CraftOrigin.
 */
public class Product extends BaseEntity implements Identifiable {

    private String productSku;
    private String name;
    private Long artisanId;
    private Long originId;
    private String materials;
    private String description;
    private MoneySantim unitPrice;
    private ProductStatus status;

    public Product() {
        this.productSku = "";
        this.name = "";
        this.materials = "";
        this.description = "";
        this.unitPrice = MoneySantim.ZERO;
        this.status = ProductStatus.ACTIVE;
    }

    public Product(Long id, String productSku, String name, Long artisanId, Long originId,
                   String materials, String description, MoneySantim unitPrice,
                   ProductStatus status, Instant createdAt, Instant updatedAt) {
        super(id, createdAt, updatedAt);
        this.productSku = safeTrim(productSku);
        this.name = safeTrim(name);
        this.artisanId = artisanId;
        this.originId = originId;
        this.materials = safeTrim(materials);
        this.description = safeTrim(description);
        this.unitPrice = unitPrice != null ? unitPrice : MoneySantim.ZERO;
        this.status = status != null ? status : ProductStatus.ACTIVE;
    }

    public String getProductSku() {
        return productSku;
    }

    public void setProductSku(String productSku) {
        this.productSku = requireNonBlank(productSku, "Product SKU");
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = requireNonBlank(name, "Product name");
    }

    public Long getArtisanId() {
        return artisanId;
    }

    public void setArtisanId(Long artisanId) {
        this.artisanId = Objects.requireNonNull(artisanId, "artisanId");
    }

    public Long getOriginId() {
        return originId;
    }

    public void setOriginId(Long originId) {
        this.originId = Objects.requireNonNull(originId, "originId");
    }

    public String getMaterials() {
        return materials;
    }

    public void setMaterials(String materials) {
        this.materials = requireNonBlank(materials, "Materials");
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = safeTrim(description);
    }

    public MoneySantim getUnitPrice() {
        return unitPrice;
    }

    public void setUnitPrice(MoneySantim unitPrice) {
        Objects.requireNonNull(unitPrice, "unitPrice");
        this.unitPrice = MoneySantim.ofBoundedUnitPriceSantim(unitPrice.getSantim());
    }

    public ProductStatus getStatus() {
        return status;
    }

    public void setStatus(ProductStatus status) {
        this.status = Objects.requireNonNull(status, "status");
    }

    @Override
    public String getIdentityCode() {
        return productSku;
    }

    @Override
    public String getDisplayLabel() {
        return name + " (" + productSku + ")";
    }

    @Override
    public void validate() {
        requireNonBlank(productSku, "Product SKU");
        requireNonBlank(name, "Product name");
        if (artisanId == null || artisanId <= 0) {
            throw new ValidationException("Artisan is required.");
        }
        if (originId == null || originId <= 0) {
            throw new ValidationException("Craft origin is required.");
        }
        requireNonBlank(materials, "Materials");
        if (unitPrice == null || unitPrice.getSantim() > MoneySantim.MAX_UNIT_PRICE_SANTIM) {
            throw new ValidationException("Valid unit price within allowed range is required.");
        }
        if (status == null) {
            throw new ValidationException("Product status is required.");
        }
    }
}
