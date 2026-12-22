package com.tibeb.service;

import com.tibeb.domain.DuplicateOrConflictException;
import com.tibeb.domain.Product;
import com.tibeb.domain.ProductStatus;
import com.tibeb.domain.SaleLedgerView;
import com.tibeb.domain.SaleRecord;
import com.tibeb.domain.SaleRecordStatus;
import com.tibeb.domain.ValidationException;
import com.tibeb.persistence.ProductDao;
import com.tibeb.persistence.SaleRecordDao;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/**
 * Admin-enforced service for the append-only sales & distribution ledger (#9).
 */
public class SalesService {

    private static final String CODE_PREFIX = "SAL";

    private final SaleRecordDao saleRecordDao;
    private final ProductDao productDao;
    private final AuthService authService;
    private final Clock clock;

    public SalesService(SaleRecordDao saleRecordDao, ProductDao productDao, AuthService authService) {
        this(saleRecordDao, productDao, authService, Clock.systemDefaultZone());
    }

    SalesService(SaleRecordDao saleRecordDao, ProductDao productDao, AuthService authService, Clock clock) {
        this.saleRecordDao = Objects.requireNonNull(saleRecordDao, "saleRecordDao");
        this.productDao = Objects.requireNonNull(productDao, "productDao");
        this.authService = Objects.requireNonNull(authService, "authService");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public String suggestNextSaleReference() {
        authService.requireAuthenticatedAdmin();
        int year = LocalDate.now(clock).getYear();
        List<String> existingRefs = saleRecordDao.findAll().stream()
                .map(SaleRecord::getSaleReference)
                .toList();
        return CodeGenerationSupport.suggestNextCode(CODE_PREFIX, year, existingRefs);
    }

    public SaleRecord recordSale(SaleRecord sale) {
        authService.requireAuthenticatedAdmin();
        Objects.requireNonNull(sale, "sale");
        long productId = ValidationSupport.requirePositiveId(sale.getProductId(), "Product ID");

        LocalDate today = LocalDate.now(clock);
        if (sale.getSaleDate() == null) {
            throw new ValidationException("Sale date is required.");
        }
        if (sale.getSaleDate().isAfter(today)) {
            throw new ValidationException("Sale date cannot be in the future.");
        }

        Product product = productDao.findById(productId)
                .orElseThrow(() -> new ValidationException("Product not found with id=" + productId));
        if (product.getStatus() != ProductStatus.ACTIVE) {
            throw new DuplicateOrConflictException(
                    "Sales can only be recorded for ACTIVE products (current status: " + product.getStatus() + ").");
        }

        int year = today.getYear();
        return CodeGenerationSupport.insertWithCollisionRetry(
                sale.getSaleReference(),
                CODE_PREFIX,
                year,
                () -> saleRecordDao.findAll().stream().map(SaleRecord::getSaleReference).toList(),
                ref -> saleRecordDao.findByReference(ref).isPresent(),
                ref -> {
                    SaleRecord candidate = new SaleRecord(
                            null,
                            ref,
                            productId,
                            sale.getQuantity(),
                            sale.getUnitPrice(),
                            sale.getUnitPrice().multiplyQuantity(sale.getQuantity()),
                            sale.getArtisanEarning(),
                            sale.getDistributionChannel(),
                            sale.getDestinationInfo(),
                            sale.getSaleDate(),
                            sale.getNotes(),
                            SaleRecordStatus.RECORDED,
                            "",
                            null,
                            null,
                            null);
                    candidate.validate();
                    return saleRecordDao.insert(candidate);
                });
    }

    public void voidSale(long saleId, String voidReason) {
        AdminSummary admin = authService.requireAuthenticatedAdmin();
        long validId = ValidationSupport.requirePositiveId(saleId, "Sale ID");
        String trimmedReason = ValidationSupport.requireNonBlank(voidReason, "Void reason");

        SaleRecord existing = saleRecordDao.findById(validId)
                .orElseThrow(() -> new ValidationException("Sale record not found with id=" + validId));
        if (existing.getRecordStatus() == SaleRecordStatus.VOIDED) {
            throw new DuplicateOrConflictException("Sale record " + existing.getSaleReference() + " is already VOIDED.");
        }
        saleRecordDao.voidSale(validId, trimmedReason, clock.instant(), admin.id());
    }

    public List<SaleLedgerView> findLedgerViews(SaleRecordStatus statusFilter) {
        authService.requireAuthenticatedAdmin();
        return saleRecordDao.findLedgerViews(statusFilter);
    }
}
