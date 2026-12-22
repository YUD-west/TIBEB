package com.tibeb.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;

/**
 * Append-only sales and product distribution record using exact santim minor units.
 */
public class SaleRecord extends BaseEntity implements Identifiable {

    private String saleReference;
    private Long productId;
    private int quantity;
    private MoneySantim unitPrice;
    private MoneySantim totalAmount;
    private MoneySantim artisanEarning;
    private DistributionChannel distributionChannel;
    private String destinationInfo;
    private LocalDate saleDate;
    private String notes;
    private SaleRecordStatus recordStatus;
    private String voidReason;
    private Instant voidedAt;
    private Long voidedByAdminId;

    public SaleRecord() {
        this.saleReference = "";
        this.quantity = 1;
        this.unitPrice = MoneySantim.ZERO;
        this.totalAmount = MoneySantim.ZERO;
        this.artisanEarning = MoneySantim.ZERO;
        this.distributionChannel = DistributionChannel.TOURIST;
        this.destinationInfo = "";
        this.saleDate = LocalDate.now();
        this.notes = "";
        this.recordStatus = SaleRecordStatus.RECORDED;
        this.voidReason = "";
    }

    public SaleRecord(Long id, String saleReference, Long productId, int quantity,
                      MoneySantim unitPrice, MoneySantim totalAmount, MoneySantim artisanEarning,
                      DistributionChannel distributionChannel, String destinationInfo,
                      LocalDate saleDate, String notes, SaleRecordStatus recordStatus,
                      String voidReason, Instant voidedAt, Long voidedByAdminId,
                      Instant createdAt) {
        super(id, createdAt, createdAt);
        this.saleReference = safeTrim(saleReference);
        this.productId = productId;
        this.quantity = quantity;
        this.unitPrice = unitPrice != null ? unitPrice : MoneySantim.ZERO;
        this.totalAmount = totalAmount != null ? totalAmount : this.unitPrice.multiplyQuantity(quantity);
        this.artisanEarning = artisanEarning != null ? artisanEarning : MoneySantim.ZERO;
        this.distributionChannel = distributionChannel != null ? distributionChannel : DistributionChannel.OTHER;
        this.destinationInfo = safeTrim(destinationInfo);
        this.saleDate = saleDate != null ? saleDate : LocalDate.now();
        this.notes = safeTrim(notes);
        this.recordStatus = recordStatus != null ? recordStatus : SaleRecordStatus.RECORDED;
        this.voidReason = safeTrim(voidReason);
        this.voidedAt = voidedAt;
        this.voidedByAdminId = voidedByAdminId;
    }

    public String getSaleReference() {
        return saleReference;
    }

    public void setSaleReference(String saleReference) {
        this.saleReference = requireNonBlank(saleReference, "Sale reference");
    }

    public Long getProductId() {
        return productId;
    }

    public void setProductId(Long productId) {
        this.productId = Objects.requireNonNull(productId, "productId");
    }

    public int getQuantity() {
        return quantity;
    }

    public void setQuantity(int quantity) {
        if (quantity <= 0 || quantity > MoneySantim.MAX_SALE_QUANTITY) {
            throw new ValidationException(
                    "Quantity must be between 1 and " + MoneySantim.MAX_SALE_QUANTITY + ".");
        }
        this.quantity = quantity;
        recomputeTotal();
    }

    public MoneySantim getUnitPrice() {
        return unitPrice;
    }

    public void setUnitPrice(MoneySantim unitPrice) {
        Objects.requireNonNull(unitPrice, "unitPrice");
        this.unitPrice = MoneySantim.ofBoundedUnitPriceSantim(unitPrice.getSantim());
        recomputeTotal();
    }

    public MoneySantim getTotalAmount() {
        return totalAmount;
    }

    public MoneySantim getArtisanEarning() {
        return artisanEarning;
    }

    public void setArtisanEarning(MoneySantim artisanEarning) {
        this.artisanEarning = Objects.requireNonNull(artisanEarning, "artisanEarning");
    }

    public DistributionChannel getDistributionChannel() {
        return distributionChannel;
    }

    public void setDistributionChannel(DistributionChannel distributionChannel) {
        this.distributionChannel = Objects.requireNonNull(distributionChannel, "distributionChannel");
    }

    public String getDestinationInfo() {
        return destinationInfo;
    }

    public void setDestinationInfo(String destinationInfo) {
        this.destinationInfo = safeTrim(destinationInfo);
    }

    public LocalDate getSaleDate() {
        return saleDate;
    }

    public void setSaleDate(LocalDate saleDate) {
        this.saleDate = Objects.requireNonNull(saleDate, "saleDate");
    }

    public String getNotes() {
        return notes;
    }

    public void setNotes(String notes) {
        this.notes = safeTrim(notes);
    }

    public SaleRecordStatus getRecordStatus() {
        return recordStatus;
    }

    public void setRecordStatus(SaleRecordStatus recordStatus) {
        this.recordStatus = Objects.requireNonNull(recordStatus, "recordStatus");
    }

    public String getVoidReason() {
        return voidReason;
    }

    public void setVoidReason(String voidReason) {
        this.voidReason = safeTrim(voidReason);
    }

    public Instant getVoidedAt() {
        return voidedAt;
    }

    public void setVoidedAt(Instant voidedAt) {
        this.voidedAt = voidedAt;
    }

    public Long getVoidedByAdminId() {
        return voidedByAdminId;
    }

    public void setVoidedByAdminId(Long voidedByAdminId) {
        this.voidedByAdminId = voidedByAdminId;
    }

    private void recomputeTotal() {
        if (unitPrice != null && quantity > 0 && quantity <= MoneySantim.MAX_SALE_QUANTITY) {
            this.totalAmount = unitPrice.multiplyQuantity(quantity);
        }
    }

    @Override
    public String getIdentityCode() {
        return saleReference;
    }

    @Override
    public String getDisplayLabel() {
        return saleReference + " (" + totalAmount.toEtbFormatted() + ")";
    }

    @Override
    public void validate() {
        requireNonBlank(saleReference, "Sale reference");
        if (productId == null || productId <= 0) {
            throw new ValidationException("Product is required for a sales record.");
        }
        if (quantity <= 0 || quantity > MoneySantim.MAX_SALE_QUANTITY) {
            throw new ValidationException(
                    "Quantity must be between 1 and " + MoneySantim.MAX_SALE_QUANTITY + ".");
        }
        if (unitPrice == null || unitPrice.getSantim() > MoneySantim.MAX_UNIT_PRICE_SANTIM) {
            throw new ValidationException("Unit price must be between 0.00 ETB and 100,000,000.00 ETB.");
        }
        MoneySantim expectedTotal = unitPrice.multiplyQuantity(quantity);
        this.totalAmount = expectedTotal;
        if (artisanEarning == null || artisanEarning.compareTo(expectedTotal) > 0) {
            throw new ValidationException("Artisan earning cannot exceed total sale amount.");
        }
        if (distributionChannel == null) {
            throw new ValidationException("Distribution channel is required.");
        }
        if (saleDate == null) {
            throw new ValidationException("Sale date is required.");
        }
        if (recordStatus == SaleRecordStatus.RECORDED) {
            if (!voidReason.isEmpty() || voidedAt != null || voidedByAdminId != null) {
                throw new ValidationException("Recorded sales cannot carry void metadata.");
            }
        } else if (recordStatus == SaleRecordStatus.VOIDED) {
            requireNonBlank(voidReason, "Void reason");
            if (voidedAt == null || voidedByAdminId == null || voidedByAdminId <= 0) {
                throw new ValidationException("Voided sales require timestamp and voiding administrator.");
            }
        } else {
            throw new ValidationException("Sale record status is required.");
        }
    }
}
