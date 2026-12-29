package com.tibeb.app;

import com.tibeb.persistence.AdministratorDao;
import com.tibeb.persistence.ArtisanDao;
import com.tibeb.persistence.ArtisanStoryDao;
import com.tibeb.persistence.BackupManager;
import com.tibeb.persistence.CatalogueQueryDao;
import com.tibeb.persistence.CraftCategoryDao;
import com.tibeb.persistence.CraftOriginDao;
import com.tibeb.persistence.DatabaseManager;
import com.tibeb.persistence.DigitalIdentityDao;
import com.tibeb.persistence.ExternalIdentityDao;
import com.tibeb.persistence.PassportQueryDao;
import com.tibeb.persistence.ProductDao;
import com.tibeb.persistence.ReportQueryDao;
import com.tibeb.persistence.SaleRecordDao;
import com.tibeb.persistence.SqliteAdministratorDao;
import com.tibeb.persistence.SqliteArtisanDao;
import com.tibeb.persistence.SqliteArtisanStoryDao;
import com.tibeb.persistence.SqliteCatalogueQueryDao;
import com.tibeb.persistence.SqliteCraftCategoryDao;
import com.tibeb.persistence.SqliteCraftOriginDao;
import com.tibeb.persistence.SqliteDigitalIdentityDao;
import com.tibeb.persistence.SqliteExternalIdentityDao;
import com.tibeb.persistence.SqlitePassportQueryDao;
import com.tibeb.persistence.SqliteProductDao;
import com.tibeb.persistence.SqliteReportQueryDao;
import com.tibeb.persistence.SqliteSaleRecordDao;
import com.tibeb.persistence.SqliteUserAccountDao;
import com.tibeb.persistence.TransactionManager;
import com.tibeb.persistence.UserAccountDao;
import com.tibeb.service.ArtisanService;
import com.tibeb.service.ArtisanStoryService;
import com.tibeb.service.AuthService;
import com.tibeb.service.BackupService;
import com.tibeb.service.CatalogueService;
import com.tibeb.service.CraftCategoryService;
import com.tibeb.service.CraftOriginService;
import com.tibeb.service.DigitalIdentityService;
import com.tibeb.service.GoogleAuthService;
import com.tibeb.service.GoogleOAuthConfig;
import com.tibeb.service.OfflinePassportQrFormatter;
import com.tibeb.service.ProductService;
import com.tibeb.service.ProductStoryAccessService;
import com.tibeb.service.QrCodeService;
import com.tibeb.service.ReportService;
import com.tibeb.service.SalesService;

import java.nio.file.Path;
import java.util.Objects;

/**
 * Dependency container wiring Phase 3 SQLite persistence and Phase 4 application services.
 */
public final class AppContext implements AutoCloseable {

    private final DatabaseManager databaseManager;
    private final TransactionManager transactionManager;
    private final BackupManager backupManager;

    private final AuthService authService;
    private final ArtisanService artisanService;
    private final CraftCategoryService craftCategoryService;
    private final CraftOriginService craftOriginService;
    private final ProductService productService;
    private final ArtisanStoryService artisanStoryService;
    private final OfflinePassportQrFormatter qrPayloadFormatter;
    private final DigitalIdentityService digitalIdentityService;
    private final QrCodeService qrCodeService;
    private final ProductStoryAccessService productStoryAccessService;
    private final CatalogueService catalogueService;
    private final SalesService salesService;
    private final ReportService reportService;
    private final BackupService backupService;

    private AppContext(DatabaseManager databaseManager) {
        this.databaseManager = Objects.requireNonNull(databaseManager, "databaseManager");
        this.databaseManager.initialize();
        this.transactionManager = new TransactionManager(this.databaseManager);
        this.backupManager = new BackupManager(this.databaseManager);

        AdministratorDao administratorDao = new SqliteAdministratorDao(transactionManager);
        UserAccountDao userAccountDao = new SqliteUserAccountDao(transactionManager);
        ExternalIdentityDao externalIdentityDao = new SqliteExternalIdentityDao(transactionManager);
        ArtisanDao artisanDao = new SqliteArtisanDao(transactionManager);
        CraftCategoryDao craftCategoryDao = new SqliteCraftCategoryDao(transactionManager);
        CraftOriginDao craftOriginDao = new SqliteCraftOriginDao(transactionManager);
        ProductDao productDao = new SqliteProductDao(transactionManager);
        ArtisanStoryDao artisanStoryDao = new SqliteArtisanStoryDao(transactionManager);
        DigitalIdentityDao digitalIdentityDao = new SqliteDigitalIdentityDao(transactionManager);
        SaleRecordDao saleRecordDao = new SqliteSaleRecordDao(transactionManager);
        CatalogueQueryDao catalogueQueryDao = new SqliteCatalogueQueryDao(transactionManager);
        PassportQueryDao passportQueryDao = new SqlitePassportQueryDao(transactionManager);
        ReportQueryDao reportQueryDao = new SqliteReportQueryDao(transactionManager);

        GoogleAuthService googleAuthService = new GoogleAuthService(
                GoogleOAuthConfig.load(this.databaseManager.getDataDirectory()));
        this.authService = new AuthService(
                administratorDao, userAccountDao, externalIdentityDao, googleAuthService);
        this.artisanService = new ArtisanService(artisanDao, authService);
        this.craftCategoryService = new CraftCategoryService(craftCategoryDao, authService);
        this.craftOriginService = new CraftOriginService(craftOriginDao, craftCategoryDao, authService);
        this.productService = new ProductService(
                productDao, artisanDao, craftOriginDao, craftCategoryDao, authService);
        this.artisanStoryService = new ArtisanStoryService(
                artisanStoryDao, artisanDao, productDao, authService);
        this.qrPayloadFormatter = new OfflinePassportQrFormatter();
        this.digitalIdentityService = new DigitalIdentityService(
                digitalIdentityDao, passportQueryDao, productDao, artisanStoryDao,
                qrPayloadFormatter, authService);
        this.qrCodeService = new QrCodeService(digitalIdentityService, authService);
        this.productStoryAccessService = new ProductStoryAccessService(passportQueryDao);
        this.catalogueService = new CatalogueService(
                catalogueQueryDao, craftCategoryDao, craftOriginDao, artisanDao);
        this.salesService = new SalesService(saleRecordDao, productDao, authService);
        this.reportService = new ReportService(reportQueryDao, saleRecordDao, authService);
        this.backupService = new BackupService(backupManager, authService);
    }

    public static AppContext openDefault() {
        return new AppContext(new DatabaseManager());
    }

    public static AppContext open(Path dataDirectory) {
        return new AppContext(new DatabaseManager(Objects.requireNonNull(dataDirectory, "dataDirectory")));
    }

    public DatabaseManager databaseManager() {
        return databaseManager;
    }

    public TransactionManager transactionManager() {
        return transactionManager;
    }

    public AuthService authService() {
        return authService;
    }

    public ArtisanService artisanService() {
        return artisanService;
    }

    public CraftCategoryService craftCategoryService() {
        return craftCategoryService;
    }

    public CraftOriginService craftOriginService() {
        return craftOriginService;
    }

    public ProductService productService() {
        return productService;
    }

    public ArtisanStoryService artisanStoryService() {
        return artisanStoryService;
    }

    public OfflinePassportQrFormatter qrPayloadFormatter() {
        return qrPayloadFormatter;
    }

    public DigitalIdentityService digitalIdentityService() {
        return digitalIdentityService;
    }

    public QrCodeService qrCodeService() {
        return qrCodeService;
    }

    public ProductStoryAccessService productStoryAccessService() {
        return productStoryAccessService;
    }

    public CatalogueService catalogueService() {
        return catalogueService;
    }

    public SalesService salesService() {
        return salesService;
    }

    public ReportService reportService() {
        return reportService;
    }

    public BackupService backupService() {
        return backupService;
    }

    @Override
    public void close() {
        databaseManager.close();
    }
}
