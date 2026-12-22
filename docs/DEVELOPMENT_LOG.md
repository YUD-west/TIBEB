# TIBEB — Development Phase Log

## Phase 1: Environment Inspection and Project Initialization
- **Date:** 2026-12-03
- **JDK:** Oracle JDK `24.0.2` (`C:\Program Files\Java\jdk-24`)
- **Maven:** Apache Maven `3.9.16` (`C:\Users\Administrator\AppData\Local\Programs\Apache\apache-maven-3.9.16`, SHA-512 verified)
- **Installer Tool:** Inno Setup `6.7.3` (`C:\Users\Administrator\AppData\Local\Programs\Inno Setup 6\ISCC.exe`)
- **Completed Deliverables:**
  - Verified environment tools and user environment variables (`JAVA_HOME`, `MAVEN_HOME`, `PATH`).
  - Created standard Maven directory layout under `C:\Users\Administrator\Desktop\TIBEB`.
  - Created `pom.xml` with pinned dependencies (`flatlaf 3.8`, `sqlite-jdbc 3.54.1.0`, `zxing 3.5.4`, `slf4j-api 2.0.20`, `logback-classic 1.6.8`, `junit-jupiter 6.1.3`) and JDK 24 build/shade/surefire plugins.
  - Created `.gitignore`, `README.md`, `docs/ARCHITECTURE_AND_DECISIONS.md`, and `docs/DEVELOPMENT_LOG.md`.
- **Scope Boundary Confirmed:** Zero application source files, GUI panels, database schemas, DAOs, services, or sample data generated in Phase 1.

## Phase 2: Database, OOP Domain, and GUI Architecture Design (Docs Only)
- **Date:** 2026-12-03
- **Completed Deliverables:**
  - Finalized `docs/PHASE_2_DATABASE_ARCHITECTURE.md` (v3.2, locked): 8-table 3NF schema (`artisans`, `craft_categories`, `craft_origins`, `products`, `artisan_stories`, `digital_identities`, `sales_records`, `administrators`), bounded `santim` integer financial arithmetic (`qty <= 1,000,000`, `unit_price_santim <= 10^10`), archived-category validation on product creation/reassignment + origin reactivation guard (`trg_origin_active_category_reactivate`), confirmed Option A (`products.artisan_id` immutable once `sales_records` or product-linked `artisan_stories` exist), coherent `SQLiteConfig.TransactionMode.IMMEDIATE` JDBC transactions, canonical 9-line UTF-8 NFC QR specification, WAL `busy`-checked `VACUUM INTO` backup validating source `user_version` (`1..TARGET_VERSION`) + verified same-volume Windows restore, and approved Phase 3/4 PBKDF2 benchmarking (`600,000` OWASP baseline vs. `310,000` and `210,000`).
  - Finalized `docs/PHASE_2_OOP_AND_GUI_ARCHITECTURE.md` (v1.2, locked): aligned `MoneySantim` bounds, `SQLiteConfig.TransactionMode.IMMEDIATE`, `BackupService` `user_version` validation, `PasswordHasher` benchmarking plan, Option A `ProductService` ownership guard, and `CraftOriginService` reactivation guard.
  - Aligned `docs/ARCHITECTURE_AND_DECISIONS.md` with locked Phase 2 rules (12+ char blocklist password policy, `ON DELETE RESTRICT` on `digital_identities`, `TransactionMode.IMMEDIATE`, Option A ownership).
- **Scope Boundary Confirmed:** Zero `.java`, `.sql`, `.db`, GUI, or installer files created; all Phase 2 audit defects resolved and awaiting explicit Phase 3 authorization.

## Phase 3: Database Design & Persistence Implementation
- **Date:** 2026-12-03
- **Implemented Deliverables:**
  - `src/main/resources/db/schema.sql`: Exact 8-table 3NF schema, 13 indexes, and 15 SQLite integrity triggers per `PHASE_2_DATABASE_ARCHITECTURE.md` v3.2.
  - `src/main/resources/logback.xml` & `src/test/resources/logback-test.xml`.
  - `com.tibeb.domain`: Exceptions, enums, `BaseEntity`, `Person`, `Identifiable`, `Archivable`, `MoneySantim` (exact integer `santim` arithmetic & overflow bounds), 8 domain entities, and read-only query views.
  - `com.tibeb.persistence`: `DatabaseManager` (`SQLiteConfig` with `enforceForeignKeys(true)`, `busyTimeout=5000`, `TransactionMode.IMMEDIATE`, `WAL`, startup `.prev.tmp` recovery), `SqlScriptSplitter`, `TransactionManager`, `SchemaMigrator` (9 system craft categories, `user_version` checks), `BackupManager` (`busy`-checked `wal_checkpoint(TRUNCATE)` + `VACUUM INTO` + read-only validation + staged Windows restore), `JdbcSupport`, and all 11 DAO interfaces + SQLite implementations.
  - `src/test/java/com/tibeb/`: `MoneySantimTest`, `SchemaAndTriggersTest`, `DaoCrudAndQueryTest`, and `BackupAndRestoreTest`.
- **Verification:** `mvn clean test` compiled 61 main + 4 test Java files on JDK `24.0.2` and passed **11 / 11** tests (`0` failures, `0` errors, `0` skipped) under `--enable-native-access=ALL-UNNAMED --illegal-native-access=deny`.
- **Phase 3 Remediation & Final Independent Audit:**
  - Fixed `CraftOriginDao.findByStatus()` / added `findActiveSelectable()`, hardened `BackupManager.restoreBackup()` mandatory safety-snapshot abort & post-WAL rollback recovery, and upgraded `SqlScriptSplitter` for nested `CASE...END` and `[...]` / `` `...` `` SQLite quoting.
  - Expanded suite to `18 / 18` passing tests (`MoneySantimTest` 3, `BackupAndRestoreTest` 6, `DaoCrudAndQueryTest` 2, `SchemaAndTriggersTest` 5, `SqlScriptSplitterTest` 2); Phase 3 approved by independent swarm audit (`0` blocking defects).

## Phase 4: Application Services Planning (Docs Only)
- **Date:** 2026-12-04
- **Completed Deliverables:**
  - Revised `docs/PHASE_4_IMPLEMENTATION_PLAN.md` (`v2.0`, final locked plan) incorporating all confirmed project-owner decisions:
    - Password policy: minimum 12 characters, no max cap, no character-class combination formula, no uniform-character or full-name rejection rules, while rejecting common/weak passwords and username reuse (`PBKDF2WithHmacSHA256`, 256-bit key, random salt, constant-time check, `char[]` clearing, 5-fail/15-min lockout).
    - Business rules: new digital passport issuance for `ACTIVE` products only (`TIBEB-YYYY-NNNNNN`), future sale dates rejected, unique `artisan_code`/`product_sku`/`sale_reference` with safe collision-handled code helpers, and admin add/rename/archive of craft categories.
    - Engineering requirements: DB-transaction-atomic first-admin creation (`BEGIN IMMEDIATE`), PBKDF2 benchmarking with warm-up and `>= 10` timed runs reporting median and spread, and preserved QR canonicalization & Phase 2/3 rules.
- **Verification:** Re-ran `mvn clean test` on JDK `24.0.2`: `18 / 18` tests passing (`0` failures, `0` errors, `0` skipped).
- **Phase 4 Final Audit & Blocker Remediation (2026-12-04, Docs Only):**
  - Independent read-only Phase 4 pre-implementation swarm audit verified `18 / 18` baseline tests (`0` Phase 4/5 files present) and identified 4 documentation/contract blockers (`REVISION REQUIRED`).
  - Remediated all blockers in documentation (`docs/PHASE_4_IMPLEMENTATION_PLAN.md` `v2.1`, non-destructive Errata/Addenda in `docs/PHASE_2_OOP_AND_GUI_ARCHITECTURE.md §3.3` and `docs/ARCHITECTURE_AND_DECISIONS.md §3`, preserving historical trace):
    1. Authorized bounded Phase 4 DAO extension `AdministratorDao.insertFirstIfEmpty(Administrator)` (implemented in `SqliteAdministratorDao` inside a single `TransactionManager.inWriteTransaction` connection) to keep `AuthService` SQL-free and strictly atomic.
    2. Recorded formal password-policy erratum superseding Phase 2 `v1.2 §3.2` `(max 128)` and `full-name reuse` wording without silently rewriting history.
    3. Corrected `BackupService` vs `AuthService.revalidateCurrentSessionAfterRestore()` auth-guard semantics (`requireAuthenticatedAdmin()` at restore entry; post-swap lookup matching both `id` and case-insensitive `username` plus `active == true`, or clearing to Visitor Mode; preserving DB and session on failed restore).
    4. Resolved `ReportFilter` semantics against parameterless `ReportQueryDao`, standardized contract placement in `com.tibeb.service`, standardized `refreshPassportSnapshot()`/`isSnapshotStale()`, added `listAdministrators()` (`AdminSummary`), specified `REVOKED` passport QR block, collision-safe code generation, positive-ID validation, preserved unrelated-field product edits, and expanded `§5` test plan across all required security, QR, CSV, report, and restore outcomes.
- **Scope Boundary Confirmed:** Zero application source, DAO interface/impl, DB schema, test, or Phase 5 GUI files created or modified; awaiting independent review and explicit Phase 4 implementation authorization.

## Phase 4: Application Services Implementation
- **Date:** 2026-12-04
- **Bounded Persistence Extension (`com.tibeb.persistence`):**
  - Added `AdministratorDao.insertFirstIfEmpty(Administrator)` and implemented it in `SqliteAdministratorDao` inside a single `TransactionManager.inWriteTransaction` (`BEGIN IMMEDIATE` via `SQLiteConfig.TransactionMode.IMMEDIATE` + `setAutoCommit(false)`) connection (sharing `JdbcSupport.extractGeneratedId(...)`), ensuring atomic count-and-insert without nested connections or SQL in `AuthService`.
- **Implemented Services, Contracts & Reports (`com.tibeb.service` — 29 files):**
  - **Authentication & Security (`#10`):** `AuthService`, `PasswordPolicy` (owner-approved `>= 12` chars, no max cap, no combo/uniform/full-name rules, blocks blank/weak/username-reuse), `PasswordHasher` (`PBKDF2WithHmacSHA256`, 16-byte random salt, 256-bit key, constant-time compare, `char[]` clearing), `AdminSummary` (no `passwordHash`).
  - **Offline QR & Visitor Discovery (`#5`, `#6`, `#7`, `#8`):** `QrPayloadFormatter`, `PassportSnapshot`, `OfflinePassportQrFormatter` (9-line `\n`, NFC, `<= 850` B UTF-8 surrogate-safe truncation, payload-only SHA-256), `DigitalIdentityService` (`ACTIVE`-only `issuePassport`, `TIBEB-YYYY-NNNNNN`, `isSnapshotStale()`, `refreshPassportSnapshot()`), `QrCodeService` (ZXing `3.5.4` PNG/image export blocking `REVOKED`), `ProductStoryAccessService`, `CatalogueService`.
  - **Registry, Sales, Reports & Backup (`#1`–`#4`, `#9`, `#10`):** `CodeGenerationSupport`, `ArtisanService`, `CraftCategoryService`, `CraftOriginService`, `ProductService` (Option A immutability + unrelated edits when archived), `ArtisanStoryService`, `SalesService` (`ACTIVE`-only, future-date rejection, append-only voiding), `ReportFilter`, `ReportTableData`, `ReportGenerator<T>`, `RegisteredArtisansReport`, `RegisteredProductsReport`, `CraftCategoriesReport`, `SalesAndEarningsReport` (filtered ledger & `[VOIDED]` details), `ReportService`, `CsvReportExporter` (6 formula prefixes neutralized prior to RFC-4180 quoting), `BackupService` (entry auth + 5-outcome post-restore session revalidation), `ValidationSupport`.
- **JDK `24.0.2` PBKDF2 Benchmark (`5` warm-ups + `10` timed runs per candidate):**
  - **Idle-host baseline (representative single-user desktop run):**
    - `210,000` iterations: median **`187.13 ms`** (`IQR 6.70 ms`, range `183.05–220.26 ms`)
    - `310,000` iterations: median **`282.50 ms`** (`IQR 8.28 ms`, range `273.85–296.51 ms`)
    - `600,000` iterations: median **`543.73 ms`** (`IQR 21.79 ms`, range `531.45–683.03 ms`)
  - **Loaded-host contention runs (multi-worker / heavy OS load):**
    - `210,000` iterations: initial logged median **`405.48 ms`** (`IQR 99.99 ms`, range `341.81–496.73 ms`), ranging across loaded runs from `374.63 ms` up to `835.89 ms` under heavy system load
    - `310,000` iterations: initial logged median **`601.76 ms`** (`IQR 83.85 ms`, range `499.54–729.23 ms`), ranging from `485.41 ms` up to `915.35 ms` under heavy system load
    - `600,000` iterations: initial logged median **`1,066.45 ms`** (`IQR 184.02 ms`, range `967.96–1,488.73 ms`), ranging from `1,026.15 ms` up to `2,190.18 ms` under heavy system load
  - **Locked Default (`PasswordHasher.DEFAULT_ITERATIONS`):** **`310,000`** iterations (per `PHASE_4_IMPLEMENTATION_PLAN.md §4` Step 5 & owner-authorized Option A: highest approved candidate whose idle-host median `282.50 ms` satisfies `<= 350 ms`; per-row hash encoding continues supporting `210,000`, `310,000`, and `600,000` verification seamlessly).
- **Service Test Suite (`src/test/java/com/tibeb/service/` — 3 test classes, 11 test methods):**
  - `AuthServiceAndSecurityTest` (4), `QrCanonicalizationAndServiceTest` (2), `RegistrySalesAndReportServiceTest` (5); total `29` tests across `8` test classes (`18` Phase 3 + `11` Phase 4).
- **Phase 4 Audit Remediation (2026-12-04):**
  - Switched `SalesService`, `ArtisanService`, `ProductService`, and `DigitalIdentityService` from UTC-forced `LocalDate` checks to `Clock.systemDefaultZone()` / `LocalDate.now(clock)` so desktop dates match local Ethiopian (`Africa/Addis_Ababa`, `UTC+3`) wall-clock dates; updated `SalesService` code-scanning to use single-table `SaleRecordDao.findAll()`.
  - Fixed `CraftOriginService.updateOrigin()` so edits to unrelated fields of an already-`ACTIVE` origin succeed even after its parent category is archived, while preserving category-change and `ARCHIVED -> ACTIVE` reactivation guards.
  - Cleaned `QrCodeService` (removed unused `passportQueryDao`/`formatter` fields), enforced `MAX_PASSPORT_CODE_BYTES = 48` in `OfflinePassportQrFormatter`, enforced trimmed min length `12` and removed dead denylist branch in `PasswordPolicy`, hardened `PasswordHasher.verify` with `split("\\$", -1)`, and verified `"UNIQUE"` cause in `CodeGenerationSupport.insertWithCollisionRetry`.
  - Expanded tests to prove genuine SQLite transaction rollback (`TransactionManager.inWriteTransaction`), SQLite-backed collision advancement/exhaustion/non-retry across `ArtisanService`, `ProductService`, and `SalesService`, `CraftOrigin`/`Product`/`Artisan`/`Story`/`Category` CRUD + Option A locks after RECORDED & VOIDED sales, populated/empty/filtered/cross-checked reports, end-to-end CSV export, `BackupManager` safety snapshots + corrupt/missing-table/`user_version=0`/future rejections + real SQLite `BEGIN EXCLUSIVE` busy-abort session preservation, EAT timezone sales bounds, `REVOKED`/`reactivatePassport`/spaceless Unicode QR bounds + all embedded-field staleness vectors, Visitor `#7`/`#8` lookups & auth sweeps, and full `AuthService` negative/positive/mid-session-delete coverage.
  - **Remaining Phase 4 Verification Hardening (2026-12-04):**
    - Updated `SalesAndEarningsReport` (and `ReportService`) so both filtered and unfiltered runs aggregate atomically from the single `SaleRecordDao.findLedgerViews(...)` snapshot (eliminating cross-transaction skew between rows and summary lines); extracted shared `DigitalIdentityService.formatLivePayload(...)`; refreshed `AuthService.currentAdmin` after `changePassword`.
  - **Final Phase 4 Test & Plan Remediation (2026-12-05):**
    - Restored `RegistrySalesAndReportServiceTest` coverage for `voidSale()` blank/null reason (`ValidationException`), double voiding (`DuplicateOrConflictException`), `recordSale()` `UNAVAILABLE` product rejection, `artisanEarning > totalAmount`, out-of-range `quantity`/`unitPrice` bounds via `recordSale()`, and post-sale `ProductStatus.ACTIVE` verification.
    - Aligned `docs/PHASE_4_IMPLEMENTATION_PLAN.md` lines `48–49` (`DigitalIdentityService` -> `QrPayloadFormatter`; `QrCodeService` -> `DigitalIdentityService`, ZXing, `AuthService`).
  - **Final Phase 4 Blocker Resolution (2026-12-05 — Owner-Authorized Option A):**
    - Changed `PasswordHasher.DEFAULT_ITERATIONS` from `210_000` to **`310_000`** (`PasswordHasher.java:30`) based on idle-host Oracle JDK `24.0.2` benchmark compliance (`282.50 ms <= 350 ms`, highest qualifying approved candidate under `PHASE_4_IMPLEMENTATION_PLAN.md §4` Step 5), updating Javadoc and benchmark documentation with both idle-host and loaded-host figures and closing the prior PBKDF2 exception item.
    - Preserved `PBKDF2WithHmacSHA256`, 16-byte `SecureRandom` salt, 256-bit key length, constant-time `MessageDigest.isEqual`, and per-row iteration verification across `210,000`, `310,000`, and `600,000`.
    - Updated `AuthServiceAndSecurityTest` to assert `DEFAULT_ITERATIONS == 310_000`, verify `pbkdf2_sha256$310000$` on `PasswordHasher.hash()`, `AuthService.createFirstAdministrator()`, `AuthService.createAdministrator()`, and `AuthService.changePassword()`, and verify per-row authentication compatibility for `210_000`, `310,000`, and `600_000` hashes via both `PasswordHasher.verify()` and SQLite-backed `AuthService.login()`.
- **Scope Boundary Confirmed:** Zero Phase 5 classes (`src/main/java/com/tibeb/{app,ui}`, `installer/` remain at `0` files), zero domain/schema modifications, zero unapproved features; ready for Phase 4 sign-off and awaiting explicit Phase 5 authorization.

## Phase 5: Desktop GUI, App Layer & Windows Installer
- **Date:** 2026-12-05
- **Stage 0 — Planning (`docs/PHASE_5_IMPLEMENTATION_PLAN.md` v1.0):**
  - Inspected repository design assets (`0` external images/mockups present; confirmed zero unverified external assets), Phase 2/3/4 specifications, service contracts, JDK `24.0.2` (`jpackage`, `jdeps`), Maven `3.9.16`, and Inno Setup `6.7.3`.
  - Documented GUI architecture, navigation, screen-by-screen plan, 10-functionality mapping, Swing/FlatLaf visual identity + vector motifs + animated chart integration, Swing EDT test plan, and Windows `.exe`/installer packaging strategy.
- **Stage 1 & 2 — Application Bootstrap, Visual Identity & Visitor/Auth Screens:**
  - Implemented `com.tibeb.app.AppContext` (wires `DatabaseManager`, `TransactionManager`, `BackupManager`, all `11` DAOs, `OfflinePassportQrFormatter`, and all `13` services) and `com.tibeb.app.Main` (EDT exception handler, `TibebTheme.install()`, `AppContext` lifecycle, first-run prompt, shutdown hook).
  - Implemented `TibebTheme` (FlatLaf `3.8`, Forest Green `#1B4332`, Deep Moss `#2D6A4F`, Heritage Gold `#C9A227`, Soft Gold `#F3E7C3`, Ivory `#FAF7F0`, Warm Parchment `#F2ECE0`, Charcoal `#1F2421`, Muted Slate `#5C645E`, Alert Crimson `#9B2226`, `StatusBadgeRenderer`), `TibebBrandIcon` (vector diamond emblem + multi-res `.ico` writer), `TibebPatternBanner` (Java 2D Ethiopian woven diamond trim), `TibebAssetSupport` (license-manifest asset loader), `AsyncTaskRunner` (`SwingWorker` off-EDT bridge), `UiErrorHandler` (typed domain/service exception dialogs + SLF4J/Logback logging), `AnimatedSummaryBarChart` (`javax.swing.Timer` smooth transition bar chart), `TibebView`, `ComboItem`, `AuthDialogs` (`FirstAdminSetupDialog`, `AdminLoginDialog`, `ChangePasswordDialog`), `MainFrame`, `CataloguePanel` (`#8`), and `ProductStoryPanel` (`#7`).
- **Stage 3 & 4 — Registry, Stories, QR Identity, Sales & Admin Workspace Panels:**
  - Implemented `ArtisansPanel` (`#1`, auto-code suggestion, potential duplicate confirmation), `OriginsAndCategoriesPanel` (`#3` & `#10`), `ProductsPanel` (`#2`, exact ETB pricing, Option A artisan lock UX), `ArtisanStoriesPanel` (`#4`), `DigitalIdentityQrPanel` (`#5` & `#6`, live ZXing `BufferedImage` preview, canonical 9-line payload inspector, staleness badge, refresh/revoke/reactivate, PNG export), `SalesPanel` (`#9`, `ACTIVE`-only sales, santim preview, append-only ledger + `[VOIDED]` void workflow), and `AdminReportsPanel` (`#10`, 4 polymorphic reports, formula-safe CSV export, animated report chart, administrator CRUD, WAL-safe backup & verified restore with `MainFrame` session revalidation).
  - Enforced strict layer separation: static test confirms `com.tibeb.ui` contains zero `com.tibeb.persistence`, `java.sql.*`, or `java.net.*` imports.
- **Stage 5 — Phase 5 Automated Tests (`src/test/java/com/tibeb/{app,ui}/`):**
  - `AppContextLifecycleTest` (`1` test): verified `AppContext` offline SQLite initialization, 9 seeded categories, icon/`.ico` export, license-manifest asset check, and strict static UI layer isolation.
  - `TibebGuiWorkflowsTest` (`2` tests): verified full Swing EDT end-to-end execution across Visitor Mode, `AuthDialogs` (`FirstAdminSetupDialog`, `AdminLoginDialog`, `ChangePasswordDialog`), all 10 approved functionalities (`#1`–`#10`), Option A lock feedback, PNG QR round-trip decode via ZXing, CSV export content, `[VOIDED]` ledger display, and post-restore session revalidation.
- **Stage 6 — Windows Executable & Inno Setup Installer (`installer/`):**
  - Added `installer/tibeb.ico`, `installer/tibeb-installer.iss`, and `installer/build-windows-installer.ps1`.
  - Measured minimal JDK `24.0.2` module dependencies via `jdeps --multi-release 24` (`java.base,java.desktop,java.naming,java.sql`).
  - Packaged `target/app-image/TIBEB/TIBEB.exe` via `jpackage` (`--enable-native-access=ALL-UNNAMED --illegal-native-access=deny -Dflatlaf.useNativeLibrary=false`) and compiled `target/installer/TIBEB-Setup-1.0.0.exe` via Inno Setup `6.7.3`.
- **Landing Experience & Offline 1080p MP4 Video Background Integration (`HomeLandingPanel`, `HomeVideoBackground`, `HomeVideoCatalog`):**
  - Prepared `src/main/resources/videos/{landscapes,cultural-heritage,artisans,national-identity}/` asset folders and bundled the owner-supplied `1920x1080` H.264/AVC MP4 `cultural-heritage/tibeb-bg-1080.mp4` (`55 s`, fast-start `moov` header, `13,690,295` bytes, muted) from `TIBEB Background Preview.zip`, documented in `src/main/resources/assets/LICENSES.txt`.
  - Added OpenJFX `24.0.2` (`javafx-swing`, `javafx-media`, `javafx-controls`) to `pom.xml` (unshaded via `maven-shade-plugin` `org.openjfx:*` exclusion and bundled as native Windows runtime modules inside `installer/build-windows-installer.ps1` via `jpackage --module-path` + `--enable-native-access=ALL-UNNAMED,javafx.graphics,javafx.media`).
  - Implemented `HomeVideoCatalog` (local file-URI extraction/caching into `%LOCALAPPDATA%\TIBEB\cache\videos` with zero `java.net.*` imports) and `HomeVideoBackground` (`JFXPanel` + muted looping `MediaPlayer` with `50% 30%` cover aspect framing, live `currentTime` playback listener, Pause/Play toggle, automatic pause when leaving `CARD_HOME`, clean disposal in `MainFrame.dispose()` and `Platform.exit()` on window close in `Main`, and automatic fallback to `HomeBackdrop` Java 2D motion diagram).
  - Implemented all 5 visual layers inside `HomeLandingPanel` (`HeroOverlay`): Layer 1 full-bleed `1080p` video, Layer 2 vertical & radial forest-green night scrims, Layer 3 gold hairline border + 4 mirrored Ethiopian tibeb corner ornaments with terracotta (`#A65E3A`) dot medallions (`HomeArt.paintTibebCornerFrame`), Layer 4 38 floating golden dust motes, and Layer 5 interactive header/hero/smart-search controls + live synchronized 8-chapter video captions + footer `Pause Video` control.
  - Updated `AppContextLifecycleTest` and `TibebGuiWorkflowsTest` to verify the bundled `1080p` MP4 asset, `HomeVideoCatalog` discovery, live JavaFX `MediaPlayer` readiness + Pause/Play UI toggle, static UI isolation, and all `#1`–`#10` GUI workflows.
- **Verification:** Clean `mvn clean package` build, `32 / 32` JUnit tests (`0` failures, `0` errors, `0` skipped), silent Windows installation/launch/SQLite initialization/uninstallation verified on Windows 11; Phase 3 domain/schema contracts remain intact and strictly offline.

## Post-Phase-5 Remediation (Priorities 1–6)
- **Date:** 2026-12-22
- **Baseline Preservation:**
  - Verified pre-remediation external archives under `C:\Users\Administrator\Desktop\TIBEB-Backups` (`TIBEB-project-backup-2026-12-22.zip`, `TIBEB-appdata-backup-2026-12-22.zip`) and initialized local Git baseline commit prior to source edits using `.gitignore`.
- **Priority 1 — Swing EDT Thread-Safety:**
  - `ProductsPanel` (`registerProduct`, `updateProduct`, `captureDraftOnEdt`), `SalesPanel` (`recordSale`, `captureSaleDraftOnEdt`), `CataloguePanel` (`refreshData`), and `AdminReportsPanel` (`runSelectedReport`, `exportCsvToPath`, `captureFilterOnEdt`) now snapshot form/filter inputs synchronously on the EDT before invoking `AsyncTaskRunner.run(...)` workers.
  - Added generation sequence guards (`searchGeneration` in `CataloguePanel`, `lookupGeneration` in `ProductStoryPanel`, `reportGeneration` in `AdminReportsPanel`) and `MainFrame.showCard(..., boolean refreshView)` so out-of-order `SwingWorker` completions cannot overwrite newer search, story-lookup, or report results.
  - `MainFrame` (`syncSessionUi`, `openAdminLogin`, `refreshAdminPresenceAsync`) moved `AuthService.hasAnyAdministrator()` JDBC checks off the Swing EDT via `AsyncTaskRunner` using cached UI state synchronization.
- **Priority 2 — Authentication Concurrency & Async Guards:**
  - Extended `AsyncTaskRunner.run(...)` with an overload accepting an EDT `onFinally` completion callback executed in `SwingWorker.done()` prior to modal error dialogs.
  - `AuthDialogs` (`FirstAdminSetupDialog`, `AdminLoginDialog`, `ChangePasswordDialog`) and `AdminReportsPanel` (`createAdmin`, `updateSelectedProfile`, `toggleSelectedActive`) now guard against re-entry and keep submit controls disabled across asynchronous `PBKDF2WithHmacSHA256` (`310,000` iterations) execution, re-enabling them cleanly only via the EDT `onFinally` callback.
- **Priority 3 — Functionality #10 Reporting Chart & Backup UI:**
  - Updated `AdminReportsPanel.buildChartMetrics` to resolve `"Product Status"` on `Registered Products Report` alongside `"Status"` on artisan/category reports, exposed `AnimatedSummaryBarChart.getMetrics()`, removed unused `lastReportData`, and added a `*.db` `FileNameExtensionFilter` in `AdminReportsPanel.chooseAndRestoreBackup()`.
- **Priority 4 — Home Smart Search Restoration (#7 / #8 Option A):**
  - Restored `HomeSearchBox` and `HomeControls.RouteHint` visibility inside `HomeLandingPanel` with width-aware `doLayout()` positioning (`showPill` / `showTag` / `expandedWidth` clamping) across `1120x720` minimum and `1320x820` layouts in both Visitor and Admin modes, bound `Ctrl+F` to `search.expand()`, and ensured `HomeSearchBox` expands on programmatic or typed input.
- **Priority 5 — Persistence & Packaging/Docs Polish:**
  - Updated `SqliteDigitalIdentityDao.insert` to preserve non-null `Clock`-supplied `issuedAt` timestamps passed from `DigitalIdentityService`.
  - Parameterized Inno Setup `ISCC.exe` lookup in `installer/build-windows-installer.ps1` and documented standalone shaded-JAR OpenJFX flags vs. packaged `TIBEB.exe` execution in `README.md` (without rebuilding binaries).
- **Priority 6 — Regression Tests & Audit Follow-Up Corrections:**
  - Added `QrCanonicalizationAndServiceTest.digitalIdentityDaoPreservesClockIssuedAtTimestamp`, `TibebGuiWorkflowsTest.remediationRegressionsEdtValidationChartsAndHomeSmartSearch`, and `TibebGuiWorkflowsTest.firstRunSetupStartupPromptWorksEndToEndOnEdt` (exercising `MainFrame.checkFirstRunSetupPrompt()` on fresh and populated databases), plus async button-disable assertions in `authDialogsEnforcePolicyLockoutAndPasswordChangeCleanly`.
  - Cleared `newPasswordField` and `confirmPasswordField` contents immediately on `AdminReportsPanel.createAdmin()` submission failure (both mismatch and async validation/auth failure) while keeping `char[]` cleanup via `TibebTheme.clearChars(...)`.
  - Added `mutationInFlight` / `exportInFlight` / `csvExportInFlight` / `backupOrRestoreInFlight` duplicate-action guards and `onFinally` button restoration across `ArtisansPanel`, `OriginsAndCategoriesPanel`, `ProductsPanel`, `ArtisanStoriesPanel`, `DigitalIdentityQrPanel`, `SalesPanel`, `AdminReportsPanel`, and `MainFrame.openFirstAdminSetup()`.
  - Added `HomeSearchBox.reset()` / `HomeLandingPanel.resetSearch()` triggered on search submission and Home navigation departure (`MainFrame.showCard`) so returning to `CARD_HOME` leaves `HomeSearchBox` and `RouteHint` consistently reset.
