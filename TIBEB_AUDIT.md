# TIBEB Desktop — Step 1 Read-Only Technical Audit

- **Project Audited:** `C:\Users\Administrator\Desktop\TIBEB`
- **Stack:** Java 24 (`maven.compiler.release = 24`), Swing + FlatLaf `3.8`, OpenJFX `24.0.2` (`javafx-swing`, `javafx-media`, `javafx-controls`), SQLite JDBC `3.54.1.0` (WAL mode + `PRAGMA foreign_keys = ON`), ZXing `3.5.4`, SLF4J `2.0.20` / Logback `1.6.8`, Maven `pom.xml` (`maven-shade-plugin`).
- **Audit Scope:** Read-only code, resource, schema, and host font inspection. Zero existing source, resource, schema, database, or packaging files modified. Zero passwords, password hashes, usernames, or stored record data included.

---

## 1. Screens, Dialogs, and Navigation Paths

### 1.1 Application Entry & Shell Architecture
- **Entry Point (`com.tibeb.app.Main`):** Installs `TibebTheme.install()` (FlatLaf Light + `flatlaf.useNativeLibrary=false`), opens `AppContext.openDefault()` (`DatabaseManager` resolving `%LOCALAPPDATA%\TIBEB\tibeb.db` or `~/.tibeb/tibeb.db`), constructs `MainFrame`, displays it on the Swing EDT, and invokes `frame.checkFirstRunSetupPrompt()`. Window closure closes `AppContext` and calls JavaFX `Platform.exit()`.
- **Main Frame (`com.tibeb.ui.MainFrame`):** Single `JFrame` (`minimumSize = 1120x720`, `defaultSize = 1320x820`) hosting a `CardLayout` (`workspaceCards`) with **10** named workspace cards plus surrounding outer shell chrome:
  - **Outer Shell Header (`headerWrapper`):** Shown on all cards except `CARD_HOME`. Contains `headerBar` (`TibebTheme.FOREST_GREEN`: 36px `TibebBrandIcon`, `"TIBEB"` title/subtitle, `modePillLabel`, auth action buttons `First-Run Admin Setup`, `Admin Sign In`, `Change Password`, `Return to Visitor Mode`) and a south `10px` `TibebPatternBanner`.
  - **Left Navigation Sidebar (`sidebar`, width `240px`):** Shown on all cards except `CARD_HOME`. Contains `DISCOVERY (VISITOR & ADMIN)` (3 buttons), `ADMINISTRATION` (`adminNavSection`, visible only when an administrator is signed in, 7 buttons), and a bottom offline SQLite filename badge.
  - **Bottom Status Bar (`statusBar`):** Shown on all cards except `CARD_HOME`; displays `statusBarLabel` async progress and completion text.

### 1.2 Workspace Screens (`CardLayout` Cards)

| Card ID | Class | Auth Role | UI Controls & Primary Regions | Outgoing Navigation Paths |
| --- | --- | --- | --- | --- |
| `home` (`CARD_HOME`) | `HomeLandingPanel` | Visitor & Admin | Full-bleed hero canvas: `HomeVideoBackground` (`JFXPanel`, muted looping `tibeb-bg-1080.mp4`) + `HeroOverlay` + Java 2D `HomeBackdrop` fallback + dust animation; header row (`BrandButton` `TIBEB ጥበብ`, `NavTab`s: `Home`, `Catalogue`, `Story Access`, `Administration` [Admin-only dropdown], collapsible `HomeSearchBox` + `RouteHint`, `StatusPill`, `PillButton` `adminBtn`); hero headline + `Explore Collection` (`ctaExplore`) + `Verify Story Access` (`ctaVerify`); footer version + `Pause Video` toggle (`videoToggleBtn`). | `BrandButton`/`Home` tab -> `home`; `Catalogue` tab / `ctaExplore` -> `catalogue`; `Story Access` tab / `ctaVerify` -> `story`; `Administration` dropdown -> `artisans`/`products`/`origins`/`stories`/`qr`/`sales`/`admin`; `HomeSearchBox` (`Enter`) / `Ctrl+F` -> `story` if query matches `^TIBEB-\d{4}-\d{6}$` or `^SKU-\d{4}-\d{4}$`, else `catalogue` (resets search & `RouteHint` on submit or card exit); `adminBtn` -> `FirstAdminSetupDialog` (0 admins), `AdminLoginDialog` (>=1 admin), or logout (signed in). |
| `catalogue` (`CARD_CATALOGUE`) | `CataloguePanel` (#8) | Visitor & Admin | Multi-criteria filter card (`keyword`, `region`, `status`, active `category`, selectable `origin`, active `artisan`, `Clear Filters`, `Search Catalogue`); 11-column results table (`ID`, `SKU`, `Product Name`, `Category`, `Origin`, `Region`, `Artisan`, `Unit Price`, `Status`, `Passport Code`, `Identity Status`); footer count label + `Open Product Story & Passport (#7)`. | Selecting a row + clicking `Open Product Story & Passport (#7)` or double-clicking a row -> switches to `story` (`refresh=false`) and calls `ProductStoryPanel.loadByProductId(productId)`. |
| `story` (`CARD_STORY`) | `ProductStoryPanel` (#7) | Visitor & Admin | Lookup bar (`Passport Code`, `Lookup by Passport Code`, `Product SKU`, `Lookup by Product SKU`, `Clear`); color-coded `statusBanner` (Active green / Unavailable-Archived gold / Revoked crimson); scrollable `JEditorPane("text/html")` rendering product metadata, artisan profile (including `contactInfo` when non-blank), craft origin & cultural heritage, and attached stories (product-specific or artisan-general). | Lookup self-updates current view cleanly; leaves via shell sidebar back to `home`, `catalogue`, or Admin panels. |
| `artisans` (`CARD_ARTISANS`) | `ArtisansPanel` (#1) | Admin-Only | Status filter (`ALL`, `ACTIVE`, `ARCHIVED`); 8-column artisan table (`ID`, `Code`, `Full Name`, `Region`, `Town/Community`, `Specialty`, `Exp (yrs)`, `Status`); editor form (`Artisan Code` + `Suggest`, `Full Name *`, `Region *`, `Town / Community`, `Craft Specialty *`, `Years Experience` spinner `0..100`, `Contact Info`, `Background Bio`); buttons `Clear`, `Delete`, `Reactivate`, `Archive`, `Save Changes`, `Register Artisan`. | Register warns on potential name+region duplicates via modal confirmation; auth loss triggers `onAuthLost` (`MainFrame.syncSessionUi()`), returning unauthenticated sessions to `catalogue`. |
| `origins` (`CARD_ORIGINS`) | `OriginsAndCategoriesPanel` (#3 & #10) | Admin-Only | `JTabbedPane` with 2 tabs: **Tab 1 `Craft Origins (#3)`** (5-column table + `Origin Name *`, `Region *`, `Craft Category *`, `Cultural Background *`, `Traditional Techniques` + `Clear`, `Delete`, `Reactivate`, `Archive`, `Save Changes`, `Create Origin`); **Tab 2 `Craft Categories (#10)`** (5-column table including `System` & `Status` + `Category Name *`, `Description` + `Clear`, `Reactivate`, `Archive`, `Rename / Update`, `Add Category`). | Stays in `origins`; `onAuthLost` returns unauthenticated sessions to `catalogue`. |
| `products` (`CARD_PRODUCTS`) | `ProductsPanel` (#2) | Admin-Only | 8-column product table (`ID`, `SKU`, `Product Name`, `Artisan`, `Origin`, `Materials`, `Unit Price`, `Status`); Option A rule note; form (`Product SKU` + `Suggest`, `Product Name *`, `Artisan *`, `Craft Origin *`, `Materials *`, `Unit Price (ETB) *`, `Status` [`ACTIVE`, `UNAVAILABLE`, `ARCHIVED`], `Description`); buttons `Clear`, `Delete`, `Update Status Only`, `Save Changes`, `Register Product`. | `Delete` triggers confirm dialog; Option A / DB errors show `UiErrorHandler` dialogs; `onAuthLost` returns unauthenticated sessions to `catalogue`. |
| `stories` (`CARD_STORIES`) | `ArtisanStoriesPanel` (#4) | Admin-Only | Top `Artisan Scope` filter dropdown; 6-column story table (`ID`, `Title`, `Type`, `Artisan`, `Linked Product`, `Excerpt`); form (`Artisan *`, `Linked Product` or General Artisan Story, `Story Title *`, `Story Type *` [`BACKGROUND`, `TECHNIQUE`, `HERITAGE`], `Narrative *`); buttons `Clear`, `Delete`, `Save Changes`, `Create Story`. | `Delete` confirms first; `onAuthLost` returns unauthenticated sessions to `catalogue`. |
| `qr` (`CARD_QR`) | `DigitalIdentityQrPanel` (#5 / #6) | Admin-Only | 7-column table (`Product ID`, `SKU`, `Product Name`, `Product Status`, `Passport Code`, `Identity Status`, `Snapshot` [`NONE`/`CURRENT`/`STALE`]); right pane shows passport summary, `290x290` live ZXing QR image preview (`qrImageLabel`), 9-line payload `JTextArea`; buttons `Issue Passport (#5)`, `Refresh Snapshot`, `Revoke`, `Reactivate`, `Export QR PNG (#6)...`. | `Export QR PNG` opens PNG save `JFileChooser`; `onAuthLost` returns unauthenticated sessions to `catalogue`. |
| `sales` (`CARD_SALES`) | `SalesPanel` (#9) | Admin-Only | Top `Ledger Filter` (`ALL`, `RECORDED`, `VOIDED`); 13-column append-only ledger table + `Void Selected Sale...`; entry form (`Product *` [`ACTIVE` only], `Sale Reference` + `Suggest`, `Quantity *`, `Unit Price (ETB) *`, live `Calculated Total`, `Artisan Earning (ETB) *`, `Channel *`, `Destination Info`, `Sale Date (YYYY-MM-DD) *`, `Notes`, `Clear`, `Record Sale`). | `Void Selected Sale...` prompts modal void-reason input dialog; `onAuthLost` returns unauthenticated sessions to `catalogue`. |
| `admin` (`CARD_ADMIN`) | `AdminReportsPanel` (#10) | Admin-Only | `JTabbedPane` with 3 tabs: **Tab 1 `Reports & CSV Export`** (`Report:` 4 generators, `From`/`To`, `Sale Status:` [`ALL`/`RECORDED`/`VOIDED`], `Generate Report`, `Export CSV...`, results table, `summaryArea`, live `AnimatedSummaryBarChart`); **Tab 2 `Administrator Accounts`** (6-column admin table, `Selected Full Name`, `New Username *`, `New Full Name *`, `New Password (12+) *`, `Confirm Password *`, `Change My Password...`, `Save Full Name`, `Activate / Deactivate`, `Create Administrator`); **Tab 3 `Backup & Restore`** (DB/backups path display, policy text, `Create Database Backup...`, `Restore Database Backup...`). | `Export CSV...`, `Create Database Backup...`, and `Restore Database Backup...` (`*.db` filter) open `JFileChooser`; `Change My Password...` opens modal `ChangePasswordDialog`; Restore runs confirmation dialog and revalidates active admin session (returning to Visitor Mode on `catalogue` if account missing/inactive or changed). |

### 1.3 Dialogs & Popups
1. **`AuthDialogs.FirstAdminSetupDialog` (modal):** Shown on first run when 0 administrators exist or when clicking `First-Run Admin Setup`. Fields: `Username`, `Full Name`, `Password (12+ chars)`, `Confirm Password`. Buttons: `Continue in Visitor Mode`, `Create Administrator & Sign In`.
2. **`AuthDialogs.AdminLoginDialog` (modal):** Shown when clicking `Admin Sign In` and >=1 administrator exists. Fields: `Username`, `Password`. Buttons: `Cancel`, `Sign In`.
3. **`AuthDialogs.ChangePasswordDialog` (modal):** Opened from header `Change Password` or `AdminReportsPanel`. Fields: `Current Password`, `New Password (12+ chars)`, `Confirm New Password`. Buttons: `Cancel`, `Update Password`.
4. **`JPopupMenu` (`HomeLandingPanel.showAdminMenu()`):** Opens under `Administration` tab on `CARD_HOME` in Admin mode with direct items for `#1`, `#2`, `#3`, `#4`, `#5/#6`, `#9`, `#10`.
5. **Standard Swing Modal Dialogs (`JOptionPane` & `JFileChooser`):**
   - `UiErrorHandler` warning/error dialogs for `AuthorizationException`, `ValidationException`, `DuplicateOrConflictException`, `PersistenceException`, and unexpected exceptions.
   - `JOptionPane.showConfirmDialog`: Duplicate Artisan prompt (`ArtisansPanel`), Delete confirmations (`ArtisansPanel`, `OriginsAndCategoriesPanel`, `ProductsPanel`, `ArtisanStoriesPanel`), Restore confirmation (`AdminReportsPanel`).
   - `JOptionPane.showInputDialog`: Mandatory Void Reason (`SalesPanel`).
   - `JOptionPane.showMessageDialog`: CSV Export Complete, QR Export Complete, Backup Complete, Restore Complete.
   - `JFileChooser`: Save CSV (`*.csv`), Save DB backup (`.db`), Open DB backup (`*.db` filter), Save QR PNG (`*.png`).

### 1.4 Navigation Path Summary
- **Startup Path:** `Main` -> `MainFrame` opens on `home` (Visitor Mode) -> `checkFirstRunSetupPrompt()` checks `hasAnyAdministrator()` off-EDT -> if `false`, opens `FirstAdminSetupDialog` (`Create Administrator & Sign In` unlocks Admin Mode on `home`; `Continue in Visitor Mode` leaves Visitor Mode on `home`); if `true`, stays Visitor Mode on `home` with `Admin Sign In` enabled.
- **Visitor Mode Navigation:** Restricted strictly to `home`, `catalogue`, and `story`. `MainFrame.applySessionUi(...)` hides `adminNavSection` and `homeLandingPanel.tabAdmin`, and redirects any non-public `currentCard` back to `catalogue`.
- **Admin Mode Navigation:** Unlocks all 7 admin cards in both `sidebar` and `HomeLandingPanel`'s `Administration` popup menu, plus `Change Password` and `Return to Visitor Mode` (logs out and resets shell/home controls to Visitor Mode).
- **Search Routing:** `Ctrl+F` focuses/expands `HomeSearchBox` on `home`. Typing updates `RouteHint` (`passport code` -> `#7`, `SKU` -> `#7`, anything else -> `#8`). Submitting (`Enter`) resets `HomeSearchBox` + `RouteHint` and navigates to `story` or `catalogue` (`showCard(..., false)` prevents stale refresh overwrites). Leaving `home` via any non-Home route also resets `HomeSearchBox` and `RouteHint`.

---

## 2. Implemented Feature Inventory

| Feature Requested | Status | Backing Service / Report / Panel |
| --- | --- | --- |
| **Artisans** (#1) | **Implemented** | `ArtisanService`, `ArtisansPanel` — register (auto/manual `ART-YYYY-NNNN` code), duplicate warning lookup, edit, archive/reactivate, restricted delete, status filtering. |
| **Products** (#2) | **Implemented** | `ProductService`, `ProductsPanel` — register (auto/manual `SKU-YYYY-NNNN`), exact ETB/santim pricing, `ACTIVE`/`UNAVAILABLE`/`ARCHIVED` status updates, Option A artisan immutability after linked stories/sales, restricted delete. |
| **Craft Origins** (#3) | **Implemented** | `CraftOriginService`, `OriginsAndCategoriesPanel` (Tab 1) — create, edit cultural background & traditional techniques, archive/reactivate, restricted delete. |
| **Stories** (#4) | **Implemented** | `ArtisanStoryService`, `ArtisanStoriesPanel` — create/update/delete `BACKGROUND`/`TECHNIQUE`/`HERITAGE` stories scoped to an artisan or product (enforcing artisan match). |
| **Digital Identity** (#5) | **Implemented** | `DigitalIdentityService`, `OfflinePassportQrFormatter`, `DigitalIdentityQrPanel` — issue 1:1 `TIBEB-YYYY-NNNNNN` passport (`ACTIVE` products only), canonical 9-line `<= 850` byte UTF-8 NFC payload + SHA-256 checksum, snapshot staleness check, refresh snapshot, revoke/reactivate. |
| **QR** (#6) | **Implemented** | `QrCodeService`, `DigitalIdentityQrPanel` — ZXing QR matrix encoding (`ERROR_CORRECTION=M`, `MARGIN=2`, `UTF-8`), live preview & PNG file export for `ACTIVE` identities only (`REVOKED` blocked). |
| **Story Access** (#7) | **Implemented** | `ProductStoryAccessService`, `ProductStoryPanel` — Visitor & Admin read-only lookup by Passport Code (`TIBEB-YYYY-NNNNNN`), Product SKU (`SKU-YYYY-NNNN`), or Product ID from Catalogue/Home search; displays product, artisan, origin, category, passport status banner, and stories. |
| **Catalogue / Search** (#8) | **Implemented** | `CatalogueService`, `CataloguePanel` — Visitor & Admin search filtering across keyword, region, product status, active craft category, selectable origin, and active artisan; row selection / double-click opens Product Story Access. |
| **Sales Records** (#9) | **Implemented** | `SalesService`, `SalesPanel` — `SAL-YYYY-NNNN` code suggestion, append-only `RECORDED` sale creation (`ACTIVE` products only, stored computed total, distribution channels `TOURIST`/`MUSEUM`/`EXPORTER`/`LOCAL_SHOP`/`OTHER`), ledger filtering, voiding (`VOIDED` + mandatory reason + timestamp + admin ID, no delete). |
| **Admin / Reports** (#10) | **Implemented** | `ReportService` (4 generators: `RegisteredArtisansReport`, `RegisteredProductsReport`, `CraftCategoriesReport`, `SalesAndEarningsReport`), `CsvReportExporter` (formula-injection-safe UTF-8 CSV), `AnimatedSummaryBarChart`, `CraftCategoryService` (9 seeded system categories + custom category CRUD/archival in `OriginsAndCategoriesPanel`), `AuthService` (multi-admin CRUD/profile/active/password change, 5-attempt/15-min lockout, PBKDF2 `310,000` iter), and `BackupService` (WAL-safe `VACUUM INTO` backup + read-only verified swap restore with automatic pre-restore safety snapshot & session revalidation). |

---

## 3. Domain Models, Database Schema, and Service Methods

### 3.1 Domain Model Classes (`com.tibeb.domain`)

- **Base Types & Interfaces:**
  - `BaseEntity` (`abstract`): `id (Long)`, `createdAt (Instant)`, `updatedAt (Instant)`, `validate()`, `requireNonBlank(...)`, `safeTrim(...)`.
  - `Person` (`abstract extends BaseEntity`): `fullName (String)`, `contactInfo (String)`, `validatePersonFields()`.
  - `Identifiable`: `getIdentityCode()`, `getDisplayLabel()`.
  - `Archivable`: `getStatus()`, `isActive()`.
- **Core Entity Classes & Value Objects:**
  - `Administrator extends Person implements Identifiable`: `username`, `passwordHash`, `active (boolean)`, `failedLoginAttempts (int)`, `lockedUntil (Instant)`.
  - `Artisan extends Person implements Identifiable, Archivable`: `artisanCode`, `region`, `townOrCommunity`, `craftSpecialty`, `yearsExperience (int)`, `backgroundBio`, `status (ArchivalStatus)`.
  - `CraftCategory extends BaseEntity implements Archivable`: `name`, `description`, `systemCategory (boolean)`, `status (ArchivalStatus)`.
  - `CraftOrigin extends BaseEntity implements Archivable`: `originName`, `region`, `craftCategoryId`, `craftCategoryName`, `culturalBackground`, `traditionalTechniques`, `status (ArchivalStatus)`.
  - `Product extends BaseEntity implements Identifiable`: `productSku`, `name`, `artisanId`, `originId`, `materials`, `description`, `unitPrice (MoneySantim)`, `status (ProductStatus)`.
  - `ArtisanStory extends BaseEntity`: `artisanId`, `productId (nullable)`, `title`, `storyType (StoryType)`, `narrative`.
  - `DigitalIdentity extends BaseEntity implements Identifiable`: `productId`, `passportCode`, `qrPayload`, `payloadChecksum`, `status (IdentityStatus)`, `issuedAt (Instant)`. *(Max QR payload byte limit `MAX_QR_PAYLOAD_BYTES = 850`.)*
  - `SaleRecord extends BaseEntity implements Identifiable`: `saleReference`, `productId`, `quantity`, `unitPrice (MoneySantim)`, `totalAmount (MoneySantim)`, `artisanEarning (MoneySantim)`, `distributionChannel (DistributionChannel)`, `destinationInfo`, `saleDate (LocalDate)`, `notes`, `recordStatus (SaleRecordStatus)`, `voidReason`, `voidedAt (Instant)`, `voidedByAdminId (Long)`.
  - `MoneySantim implements Comparable<MoneySantim>`: `santim (long)`, exact parsing/formatting (`parseBoundedUnitPriceEtb`, `parseEtb`, `toEtbFormatted`, `toEtbPlainString`, `multiplyQuantity`, `add`).
- **View / Report Records:**
  - `CatalogueFilter` (`keyword`, `craftCategoryId`, `originId`, `region`, `artisanId`, `status`)
  - `CatalogueItemView` (`productId`, `productSku`, `productName`, `materials`, `unitPrice`, `productStatus`, `artisanId`, `artisanCode`, `artisanName`, `artisanRegion`, `originId`, `originName`, `originRegion`, `craftCategoryId`, `craftCategoryName`, `passportCode`, `identityStatus`)
  - `ProductPassportView` (`product`, `artisan`, `craftOrigin`, `craftCategory`, `digitalIdentity`, `stories`)
  - `SaleLedgerView` (`id`, `saleReference`, `productId`, `productSku`, `productName`, `artisanId`, `artisanName`, `quantity`, `unitPrice`, `totalAmount`, `artisanEarning`, `distributionChannel`, `destinationInfo`, `saleDate`, `notes`, `recordStatus`, `voidReason`, `voidedAt`, `voidedByUsername`, `createdAt`)
  - `ArtisanReportRow`, `ProductReportRow`, `CategoryReportRow`, `SalesAuditSummary`
- **Enums & Exceptions:**
  - Enums: `ArchivalStatus {ACTIVE, ARCHIVED}`, `ProductStatus {ACTIVE, UNAVAILABLE, ARCHIVED}`, `StoryType {BACKGROUND, TECHNIQUE, HERITAGE}`, `IdentityStatus {ACTIVE, REVOKED}`, `DistributionChannel {TOURIST, MUSEUM, EXPORTER, LOCAL_SHOP, OTHER}`, `SaleRecordStatus {RECORDED, VOIDED}`.
  - Exceptions: `TibebException` -> `ValidationException`, `AuthorizationException`, `DuplicateOrConflictException`, `PersistenceException`.

### 3.2 SQLite Schema (`src/main/resources/db/schema.sql`, `PRAGMA user_version = 1`, WAL + Foreign Keys)

- **`artisans`** (`id`, `artisan_code` UNIQUE NOCASE, `full_name`, `region`, `town_or_community`, `craft_specialty`, `years_experience` `0..100`, `background_bio`, `contact_info`, `status` `ACTIVE|ARCHIVED`, `created_at`, `updated_at`; indexes on `(full_name, region)`, `(status)`).
- **`craft_categories`** (`id`, `name` UNIQUE NOCASE, `description`, `is_system` `0|1`, `status` `ACTIVE|ARCHIVED`, `created_at`, `updated_at`; index `(status)`). *Seeded by `SchemaMigrator` with 9 active system categories: Traditional Weaving, Pottery, Wood Carving, Metalwork & Crosses, Basketry, Leatherwork, Jewelry, Traditional Painting & Manuscripts, Other.*
- **`craft_origins`** (`id`, `origin_name`, `region`, `craft_category_id` FK `RESTRICT`, `cultural_background`, `traditional_techniques`, `status` `ACTIVE|ARCHIVED`, `created_at`, `updated_at`, UNIQUE `(origin_name, region, craft_category_id)`; indexes `(craft_category_id, region)`, `(status)`).
- **`products`** (`id`, `product_sku` UNIQUE NOCASE, `name`, `artisan_id` FK `RESTRICT`, `origin_id` FK `RESTRICT`, `materials`, `description`, `unit_price_santim` `0..10000000000`, `status` `ACTIVE|UNAVAILABLE|ARCHIVED`, `created_at`, `updated_at`; indexes on `artisan_id`, `origin_id`, `name`, `status`).
- **`artisan_stories`** (`id`, `artisan_id` FK `RESTRICT`, `product_id` nullable FK `SET NULL`, `title`, `story_type` `BACKGROUND|TECHNIQUE|HERITAGE`, `narrative`, `created_at`, `updated_at`; indexes on `(artisan_id, product_id, updated_at, id)`, `(product_id, updated_at, id)`).
- **`digital_identities`** (`id`, `product_id` UNIQUE FK `RESTRICT`, `passport_code` UNIQUE NOCASE, `qr_payload` `<= 850` UTF-8 bytes, `payload_checksum` length `64`, `status` `ACTIVE|REVOKED`, `issued_at`, `updated_at`).
- **`sales_records`** (`id`, `sale_reference` UNIQUE NOCASE, `product_id` FK `RESTRICT`, `quantity` `1..1000000`, `unit_price_santim` `0..10000000000`, `total_amount_santim` GENERATED ALWAYS AS `quantity * unit_price_santim` STORED, `artisan_earning_santim` `0..total`, `distribution_channel`, `destination_info`, `sale_date` `YYYY-MM-DD`, `notes`, `record_status` `RECORDED|VOIDED`, `void_reason`, `voided_at`, `voided_by_admin_id` FK `RESTRICT`, `created_at`, status/void consistency `CHECK`; indexes `(product_id, sale_date DESC)`, `(record_status, sale_date DESC)`).
- **`administrators`** (`id`, `username` UNIQUE NOCASE min len 3, `password_hash`, `full_name`, `active` `0|1`, `failed_login_attempts >= 0`, `locked_until`, `created_at`, `updated_at`).
- **Database Triggers (14 Triggers):** Active-category checks on `craft_origins` insert/category-update/reactivation; active-artisan/origin/category checks on `products` insert & update; Option A `artisan_id` immutability on `products` once sales or product stories exist; `artisan_stories` artisan-matches-product checks on insert/update; `passport_code` immutability & blocked reactivation of revoked passport for `ARCHIVED` product; `sales_records` require `ACTIVE` product on insert, append-only delete block, and core-field immutability (`RECORDED -> VOIDED` only); prevention of deactivating or deleting the last active administrator.

### 3.3 Application Services (`com.tibeb.service`)

- **`AuthService`** (`AdminSummary`): `hasAnyAdministrator()`, `getCurrentAdmin()`, `createFirstAdministrator(username, fullName, password)`, `login(username, password)`, `logout()`, `requireAuthenticatedAdmin()`, `revalidateCurrentSessionAfterRestore()`, `listAdministrators()`, `createAdministrator(username, fullName, password)`, `updateAdminProfile(adminId, fullName)`, `setAdminActive(adminId, active)`, `changePassword(currentPassword, newPassword)`. *(Auth constants: `MAX_FAILED_ATTEMPTS = 5`, `LOCKOUT_DURATION = 15m`; `PasswordPolicy.MIN_LENGTH = 12`; `PasswordHasher`: `PBKDF2WithHmacSHA256`, `DEFAULT_ITERATIONS = 310_000`, `16`-byte salt, `256`-bit key.)*
- **`ArtisanService`**: `suggestNextArtisanCode()`, `registerArtisan(Artisan)`, `updateArtisan(Artisan)`, `archiveArtisan(long)`, `reactivateArtisan(long)`, `deleteArtisan(long)`, `findPotentialDuplicates(String, String)`, `findById(long)`, `findAll()`, `findByStatus(ArchivalStatus)`.
- **`CraftCategoryService`**: `addCategory(String, String)`, `renameCategory(long, String, String)`, `archiveCategory(long)`, `reactivateCategory(long)`, `findAll()`, `findByStatus(ArchivalStatus)`.
- **`CraftOriginService`**: `createOrigin(CraftOrigin)`, `updateOrigin(CraftOrigin)`, `archiveOrigin(long)`, `reactivateOrigin(long)`, `deleteOrigin(long)`, `findAll()`, `findActiveSelectable()`.
- **`ProductService`**: `suggestNextProductSku()`, `registerProduct(Product)`, `updateProduct(Product)`, `updateProductStatus(long, ProductStatus)`, `deleteProduct(long)`, `findById(long)`, `findAll()`, `findByArtisanId(long)`.
- **`ArtisanStoryService`**: `createStory(ArtisanStory)`, `updateStory(ArtisanStory)`, `deleteStory(long)`, `findByArtisanId(long)`, `findByProductId(long)`.
- **`DigitalIdentityService`**: `issuePassport(long)`, `isSnapshotStale(long)`, `refreshPassportSnapshot(long)`, `revokePassport(long)`, `reactivatePassport(long)`, `findByProductId(long)`, `formatPassportCode(int, long)`.
- **`OfflinePassportQrFormatter` (`implements QrPayloadFormatter`):** `format(PassportSnapshot)` (9-line LF-delimited NFC canonical text `<= 850` UTF-8 bytes), `sha256Hex(String)`.
- **`QrCodeService`**: `renderQrImage(long productId, int sizePx)`, `exportQrPng(long productId, Path destinationFile, int sizePx)` (`ACTIVE` identities only).
- **`ProductStoryAccessService`** (Visitor-accessible): `findByPassportCode(String)`, `findByProductSku(String)`, `findByProductId(long)`.
- **`CatalogueService`** (Visitor-accessible): `search(CatalogueFilter)`, `listActiveCategories()`, `listSelectableOrigins()`, `listActiveArtisans()`.
- **`SalesService`**: `suggestNextSaleReference()`, `recordSale(SaleRecord)`, `voidSale(long, String)`, `findLedgerViews(SaleRecordStatus)`.
- **`ReportService` / `ReportGenerator<T>` / `CsvReportExporter`:** `getGenerators()`, `generateReport(ReportGenerator<?>, ReportFilter)`, `exportCsv(ReportGenerator<?>, ReportFilter, Path)`, `exportCsv(ReportTableData, Path)`; generators: `RegisteredArtisansReport`, `RegisteredProductsReport`, `CraftCategoriesReport`, `SalesAndEarningsReport`.
- **`BackupService`**: `createBackup(Path)`, `restoreBackup(Path)`.

---

## 4. Product and Artisan Images Storage Check

- **Product Photos & Artisan Portraits:** **Not stored and not supported anywhere in the application.**
  - `schema.sql` contains zero image, photo, thumbnail, BLOB, URL, or file-path columns across all tables (`artisans`, `craft_origins`, `products`, `artisan_stories`, `digital_identities`, `sales_records`, `craft_categories`, `administrators`).
  - `Artisan.java` and `Product.java` contain zero photo/image fields, and `ArtisansPanel`, `ProductsPanel`, `CataloguePanel`, and `ProductStoryPanel` have no image uploaders, file choosers, or image slots (`ProductStoryPanel` displays text-only HTML).
  - `%LOCALAPPDATA%\TIBEB\` contains only `tibeb.db` (`-shm`/`-wal`), `backups/`, `logs/`, and `cache/videos/` (extracted MP4 home backgrounds).
  - `src/main/resources/` contains no product or artisan image assets (only TTF fonts under `com/tibeb/ui/fonts/`, `assets/LICENSES.txt`, `db/schema.sql`, `logback.xml`, and `videos/cultural-heritage/tibeb-bg-1080.mp4`; `videos/{artisans,landscapes,national-identity}/` are empty directories).
- **Other Graphics / Exported Images Present:**
  - **QR PNGs (`#6`):** Rendered ephemerally into `BufferedImage` (`DigitalIdentityQrPanel` 290x290 live preview) and written only to user-chosen destination `.png` paths (`QrCodeService.exportQrPng`).
  - **Brand Emblem & Windows Icon:** Procedurally drawn in Java 2D (`TibebBrandIcon`) and written to `installer/tibeb.ico`.
  - **Licensed UI Asset Loader Hook:** `TibebAssetSupport.loadLicensedImage(String)` checks `/assets/LICENSES.txt` and reads `/assets/<filename>`, though zero image files exist in `src/main/resources/assets/`.

---

## 5. Design Direction Compatibility Assessment

Evaluation of the proposed draft DESIGN DIRECTION against TIBEB rules (`keep schema, business logic, service contracts, authentication and QR architecture unchanged`) and current Java 24 / Swing / FlatLaf `3.8` capabilities:

### 5.1 Major Functional / Rule Conflicts (Cannot Support As Stated Without Adjustment)
1. **Proposed Navigation Omits Visitor Discovery Screens (`#8 Catalogue` & `#7 Story Access`) and Conflicts with Auth Rules:**
   - Proposed nav: `Home, Artisans, Products, Origins, Stories, Passports, Sales, Admin` (**8 items**).
   - **Missing Visitor Workflows:** `Catalogue (#8)` and `Story Access (#7)` are absent from the nav list. In Visitor Mode (`Read-Only`), these are the **only** two operational sub-screens accessible (`ProductStoryAccessService` and `CatalogueService`).
   - **Role-Gating Conflict:** All 7 non-Home tabs listed (`Artisans, Products, Origins, Stories, Passports, Sales, Admin`) invoke admin-only services (`authService.requireAuthenticatedAdmin()` throws `AuthorizationException` if unauthenticated), and `MainFrame.applySessionUi(...)` hides Admin nav items and redirects unauthenticated users back to `CARD_CATALOGUE`. Showing those 7 tabs directly to Visitor users breaks authentication contracts or renders blocked screens; omitting `Catalogue` and `Story Access` leaves Visitor Mode with nowhere to browse or look up stories/passports from navigation.
   - **Craft Categories (`#10`) & Reports (`#10`) Placement:** Categories presently lives inside `OriginsAndCategoriesPanel` (`Tab 2`) rather than its own nav item, while Reports, CSV export, Admin Accounts, and Backup & Restore live inside `AdminReportsPanel` (`Tab 1–3`).
   - **Top-Bar Horizontal Fit at `1120px` Minimum Width:** Putting `TIBEB ጥበብ` brand lockup + 8 top nav tabs + mode status indicator + auth action buttons (plus optional `HomeSearchBox`) in one top header at `MainFrame`'s `1120px` minimum width is tight unless tabs are session-role filtered (e.g., Visitor sees `Home`, `Catalogue`, `Story Access` + search + auth trigger; Admin additionally sees admin sections/dropdown) or compactly laid out with overflow-safe spacing.
2. **Product & Artisan Images Cannot Be Supported Under Frozen Rules:**
   - Without adding DB columns/file storage contracts (prohibited by `"keep schema, business logic, service contracts ... unchanged"`), any design cards for `Artisans`, `Products`, `Catalogue`, or `Stories` cannot load stored product photos or artisan portraits — they can only display text metadata, geometric placeholders/monograms, or (on Passports/QR) generated QR codes.

### 5.2 Font Gaps (`Noto Serif`, `Noto Sans`, `Noto Sans Ethiopic`)
3. **Required `Noto Serif` and `Noto Sans` TTF Fonts Are Missing Locally:**
   - Inspected `src/main/resources/com/tibeb/ui/fonts/` and `C:\Windows\Fonts`:
     - **Bundled:** `CormorantGaramond-SemiBold.ttf`, `CormorantGaramond-SemiBoldItalic.ttf`, `HankenGrotesk-Regular.ttf`, `HankenGrotesk-Medium.ttf`, `HankenGrotesk-SemiBold.ttf`, and **`NotoSansEthiopic-Bold.ttf`**.
     - **Installed on Windows host (`C:\Windows\Fonts`):** Zero `Noto*` files exist (`ebrima.ttf`/`ebrimabd.ttf` only for Ethiopic).
   - **Gap:** Because TIBEB distributes as a self-contained offline Windows `.exe`/installer (`jpackage`), referencing `"Noto Serif"` or `"Noto Sans"` by name will silently fall back to JVM default (`Dialog`) unless `NotoSerif` and `NotoSans` (plus `NotoSansEthiopic-Regular.ttf` alongside `Bold`) TTF files are added under `src/main/resources/` and registered via `Font.createFont` + `GraphicsEnvironment.registerFont(...)`.
   - **Swing & HTML Font Rendering Limits:** `HomeFonts` is currently package-private to the landing screen and does not register fonts globally for `TibebTheme` or `ProductStoryPanel`'s `JEditorPane("text/html")` (which hardcodes `font-family:Segoe UI`). Also, `JEditorPane` uses Swing's HTML 3.2 / CSS 1 engine, and a single TTF loaded via `Font.createFont` only renders Ethiopic glyphs if Ethiopic runs explicitly use the `NotoSansEthiopic` font object rather than relying on `Noto Sans` alone.

### 5.3 Visual Style & Custom Painter Conflicts (`#FBF8F2` Flat Style, `3px` Corners, `30px` Buttons, No Shadows/Gradients, `6px` Woven Band)
4. **`HomeLandingPanel` Video & Dark Scrims vs Flat `#FBF8F2` + "No Shadows or Gradients":**
   - `HomeLandingPanel` currently paints a dark `#0D1F18` background, full-bleed `1080p` MP4 `JFXPanel` (`HomeVideoBackground`), radial and linear gradient overlays (`HeroOverlay.buildChrome`, `HomeBackdrop` `GradientPaint` and `RadialGradientPaint`), text drop shadows (`crispText`), and gradient + 6-layer glow pill buttons (`HomeControls.PillButton` at `54px`/`38px` height).
   - Supporting `#FBF8F2` background + `30px` buttons + `3px` corners + **no shadows or gradients** requires re-architecting `HomeLandingPanel` (removing gradient scrims/glows/text shadows and replacing dark hero theme with a `#FBF8F2` layout; note existing `TibebGuiWorkflowsTest` currently asserts `isVideoBackgroundReady()`, `videoToggleBtn.isVisible()`, and `HomeSearchBox.H == 38`, which would need corresponding test updates alongside approved redesign changes).
5. **FlatLaf `arc` Diameter Quirk & Native Chrome Limits (`3px corners`):**
   - In FlatLaf `3.8`, `Component.arc`, `Button.arc`, and `TextComponent.arc` specify arc **diameter**, not radius (`arc = 6` produces `3px` rounded corners; `arc = 3` produces `1.5px`).
   - Custom-painted components currently hardcode larger roundness (`AnimatedSummaryBarChart`: `8`, `HomeControls.RouteHint`: `8`, `HomeControls.PillButton`: `12`/`h`, `HomeControls.StatusPill`: `h`, `HomeSearchBox`: `38`) and would need explicit alignment.
   - OS window frame shadows/corners on Windows 11 `JFrame`/`JDialog`, `JOptionPane` defaults, and Windows `JFileChooser` internals remain governed by native OS window management / Swing LaF internals.
6. **Compact `30px` Buttons & Right-Pane Horizontal Space at `1120x720`:**
   - Setting fixed `30px` compact height works in Swing/FlatLaf, but `ArtisansPanel` (6 action buttons), `OriginsAndCategoriesPanel` (6 origin buttons / 5 category buttons), `ProductsPanel` (5 buttons), and `DigitalIdentityQrPanel` (5 buttons) sit inside ~`440–500px` wide `FlowLayout` bars on `JSplitPane` right-hand panes at `1120px` window width. Compact buttons must use tight padding/labels or wrap-aware layouts so multi-button rows do not clip or overflow vertically.
7. **`6px` 4-Color Woven Band (`TibebPatternBanner`) Legibility:**
   - `TibebPatternBanner` already allows `heightPx = 6` (`Math.max(6, heightPx)`), **but** currently only paints green + gold + white (`#1B4332`, `#C9A227`, `#FAF7F0`). Adding all 4 colors (**red `#9C3220`, gold `#D99A2B`, green `#3F5B3A`, brown `#3B2218`**) inside a `6px`-tall band leaves only `4px` of interior pixel height if top/bottom `1px` rules are kept. Intricate nested diamond outlines blur at `100%` (1x) scaling at `6px` height; crisp pixel-aligned geometric weave blocks or alternating single-fill diamonds/chevrons are required for readability at `6px`.
8. **Color Palette Contrast Calibration (`#FBF8F2`, `#3B2218`, `#6B574A`, `#E4D9C8`, `#9C3220`, `#D99A2B`, `#3F5B3A`):**
   - Fully supported in Swing/FlatLaf. Note for typography contrast: buttons/badges using gold `#D99A2B` fills must use dark text `#3B2218` (not `#FBF8F2` light text) to maintain readable contrast, and table status badges (`TibebTheme.StatusBadgeRenderer`) must preserve distinct tints for `ACTIVE`/`RECORDED`/`CURRENT`, `REVOKED`/`ARCHIVED`/`VOIDED`/`INACTIVE`, and `STALE`/`UNAVAILABLE`/`NONE`.

---

*Audit completed read-only; no project files altered outside creating this audit document. Waiting for further instructions.*
