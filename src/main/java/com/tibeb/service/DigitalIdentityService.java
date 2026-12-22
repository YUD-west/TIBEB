package com.tibeb.service;

import com.tibeb.domain.ArtisanStory;
import com.tibeb.domain.DigitalIdentity;
import com.tibeb.domain.DuplicateOrConflictException;
import com.tibeb.domain.IdentityStatus;
import com.tibeb.domain.Product;
import com.tibeb.domain.ProductPassportView;
import com.tibeb.domain.ProductStatus;
import com.tibeb.domain.ValidationException;
import com.tibeb.persistence.ArtisanStoryDao;
import com.tibeb.persistence.DigitalIdentityDao;
import com.tibeb.persistence.PassportQueryDao;
import com.tibeb.persistence.ProductDao;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.Optional;

/**
 * Admin-enforced service managing 1:1 product digital passports, canonical payload snapshots,
 * deterministic staleness detection, and revocation/reactivation lifecycle (#5).
 */
public class DigitalIdentityService {

    private final DigitalIdentityDao digitalIdentityDao;
    private final PassportQueryDao passportQueryDao;
    private final ProductDao productDao;
    private final ArtisanStoryDao artisanStoryDao;
    private final QrPayloadFormatter formatter;
    private final AuthService authService;
    private final Clock clock;

    public DigitalIdentityService(DigitalIdentityDao digitalIdentityDao,
                                  PassportQueryDao passportQueryDao,
                                  ProductDao productDao,
                                  ArtisanStoryDao artisanStoryDao,
                                  QrPayloadFormatter formatter,
                                  AuthService authService) {
        this(digitalIdentityDao, passportQueryDao, productDao, artisanStoryDao,
                formatter, authService, Clock.systemDefaultZone());
    }

    DigitalIdentityService(DigitalIdentityDao digitalIdentityDao,
                           PassportQueryDao passportQueryDao,
                           ProductDao productDao,
                           ArtisanStoryDao artisanStoryDao,
                           QrPayloadFormatter formatter,
                           AuthService authService,
                           Clock clock) {
        this.digitalIdentityDao = Objects.requireNonNull(digitalIdentityDao, "digitalIdentityDao");
        this.passportQueryDao = Objects.requireNonNull(passportQueryDao, "passportQueryDao");
        this.productDao = Objects.requireNonNull(productDao, "productDao");
        this.artisanStoryDao = Objects.requireNonNull(artisanStoryDao, "artisanStoryDao");
        this.formatter = Objects.requireNonNull(formatter, "formatter");
        this.authService = Objects.requireNonNull(authService, "authService");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /**
     * Issues a new 1:1 digital identity passport for an ACTIVE product using system-generated
     * TIBEB-YYYY-NNNNNN passport code. Rejects UNAVAILABLE and ARCHIVED products and duplicates.
     */
    public DigitalIdentity issuePassport(long productId) {
        authService.requireAuthenticatedAdmin();
        long validProductId = ValidationSupport.requirePositiveId(productId, "Product ID");

        Product product = productDao.findById(validProductId)
                .orElseThrow(() -> new ValidationException("Product not found with id=" + validProductId));
        if (product.getStatus() != ProductStatus.ACTIVE) {
            throw new ValidationException(
                    "New digital passports may only be issued for ACTIVE products (current status: "
                            + product.getStatus() + ").");
        }
        if (digitalIdentityDao.findByProductId(validProductId).isPresent()) {
            throw new DuplicateOrConflictException(
                    "Digital identity passport already exists for product id=" + validProductId);
        }

        int year = LocalDate.now(clock).getYear();
        String passportCode = formatPassportCode(year, validProductId);
        FormattedPayload formatted = formatLivePayload(validProductId, passportCode);

        Instant now = clock.instant();
        DigitalIdentity identity = new DigitalIdentity();
        identity.setProductId(validProductId);
        identity.setPassportCode(passportCode);
        identity.setQrPayload(formatted.payload());
        identity.setPayloadChecksum(formatted.checksum());
        identity.setStatus(IdentityStatus.ACTIVE);
        identity.setIssuedAt(now);

        return digitalIdentityDao.insert(identity);
    }

    public boolean isSnapshotStale(long productId) {
        authService.requireAuthenticatedAdmin();
        long validProductId = ValidationSupport.requirePositiveId(productId, "Product ID");

        DigitalIdentity existing = digitalIdentityDao.findByProductId(validProductId)
                .orElseThrow(() -> new ValidationException("No digital identity found for product id=" + validProductId));

        FormattedPayload live = formatLivePayload(validProductId, existing.getPassportCode());
        return !live.checksum().equalsIgnoreCase(existing.getPayloadChecksum());
    }

    public DigitalIdentity refreshPassportSnapshot(long productId) {
        authService.requireAuthenticatedAdmin();
        long validProductId = ValidationSupport.requirePositiveId(productId, "Product ID");

        DigitalIdentity existing = digitalIdentityDao.findByProductId(validProductId)
                .orElseThrow(() -> new ValidationException("No digital identity found for product id=" + validProductId));

        FormattedPayload refreshed = formatLivePayload(validProductId, existing.getPassportCode());

        digitalIdentityDao.updatePayloadAndChecksum(existing.getId(), refreshed.payload(), refreshed.checksum());
        return digitalIdentityDao.findByProductId(validProductId)
                .orElseThrow(() -> new ValidationException("Digital identity disappeared after refresh."));
    }

    private record FormattedPayload(String payload, String checksum) {
    }

    private FormattedPayload formatLivePayload(long productId, String passportCode) {
        ProductPassportView view = loadPassportViewOrThrow(productId);
        String storySummary = resolveStorySummary(view);
        String payload = formatter.format(PassportSnapshot.fromView(view, passportCode, storySummary));
        String checksum = OfflinePassportQrFormatter.sha256Hex(payload);
        return new FormattedPayload(payload, checksum);
    }

    public DigitalIdentity revokePassport(long productId) {
        return updateIdentityStatus(productId, IdentityStatus.REVOKED);
    }

    public DigitalIdentity reactivatePassport(long productId) {
        return updateIdentityStatus(productId, IdentityStatus.ACTIVE);
    }

    public Optional<DigitalIdentity> findByProductId(long productId) {
        authService.requireAuthenticatedAdmin();
        long validProductId = ValidationSupport.requirePositiveId(productId, "Product ID");
        return digitalIdentityDao.findByProductId(validProductId);
    }

    private DigitalIdentity updateIdentityStatus(long productId, IdentityStatus targetStatus) {
        authService.requireAuthenticatedAdmin();
        long validProductId = ValidationSupport.requirePositiveId(productId, "Product ID");

        DigitalIdentity existing = digitalIdentityDao.findByProductId(validProductId)
                .orElseThrow(() -> new ValidationException("No digital identity found for product id=" + validProductId));

        digitalIdentityDao.updateStatus(existing.getId(), targetStatus);
        return digitalIdentityDao.findByProductId(validProductId)
                .orElseThrow(() -> new ValidationException("Digital identity not found for product id=" + validProductId));
    }

    private ProductPassportView loadPassportViewOrThrow(long productId) {
        return passportQueryDao.findByProductId(productId)
                .orElseThrow(() -> new ValidationException("Product passport view not found for id=" + productId));
    }

    private String resolveStorySummary(ProductPassportView view) {
        Optional<ArtisanStory> productStory = artisanStoryDao.findLatestForProduct(view.product().getId());
        if (productStory.isPresent()) {
            return productStory.get().getNarrative();
        }
        Optional<ArtisanStory> generalStory = artisanStoryDao.findLatestGeneralForArtisan(view.artisan().getId());
        if (generalStory.isPresent()) {
            return generalStory.get().getNarrative();
        }
        String originBackground = ValidationSupport.safeTrim(view.craftOrigin().getCulturalBackground());
        if (!originBackground.isEmpty()) {
            return originBackground;
        }
        return OfflinePassportQrFormatter.DEFAULT_STORY;
    }

    public static String formatPassportCode(int year, long productId) {
        return String.format("TIBEB-%04d-%06d", year, productId);
    }
}
