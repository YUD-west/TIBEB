# TIBEB — Phase 5 Implementation Plan (Desktop GUI, App Layer & Windows Installer)

**Project:** TIBEB – Ethiopian Artisan Digital Identity and Craft Storytelling Platform  
**Document Version:** 1.0 (Phase 5 Execution Blueprint)  
**Target Directory:** `C:\Users\Administrator\Desktop\TIBEB`  
**Authorization:** Explicit Phase 5 authorization following Phase 4 `APPROVED FOR PHASE 5` verdict (`29/29` tests passing on Oracle JDK `24.0.2`).

---

## 1. Repository & Prerequisite Inspection Summary

- **Phase 3 & 4 Baseline (`90` main + `8` test `.java` files):**
  - `com.tibeb.domain` (`32` files, locked) — pure OOP entities, `MoneySantim`, enums, typed exceptions, and query view projections (`CatalogueFilter`, `CatalogueItemView`, `ProductPassportView`, `SaleLedgerView`, report rows).
  - `com.tibeb.persistence` (`29` files) — `DatabaseManager`, `TransactionManager`, `SchemaMigrator`, `BackupManager`, `Schema` (`8` tables, `13` indexes, `15` triggers), and all `11` DAO interfaces + SQLite implementations.
  - `com.tibeb.service` (`29` files) — `AuthService`, `PasswordHasher` (`DEFAULT_ITERATIONS = 310_000`), `PasswordPolicy`, `ArtisanService`, `CraftCategoryService`, `CraftOriginService`, `ProductService`, `ArtisanStoryService`, `OfflinePassportQrFormatter`, `DigitalIdentityService`, `QrCodeService`, `ProductStoryAccessService`, `CatalogueService`, `SalesService`, `ReportService` (`4` polymorphic `ReportGenerator<?>` implementations), `CsvReportExporter`, `BackupService`.
- **UI Design Assets Inspection:**
  - Inspected entire repository outside Java/Markdown/SQL/XML (`src/` and root): **only `.gitignore` exists** — no Claude, Pinterest, Figma, SVG, or raster mockups have been supplied in the repository yet.
  - Phase 5 therefore builds a cohesive visual system natively in Java 2D + FlatLaf `3.8` using the approved palette, custom vector Ethiopian *tibeb* diamond trim (`TibebPatternBanner`), custom vector crest icon (`TibebBrandIcon`), smooth `javax.swing.Timer` animated summary charts fed strictly by existing `ReportService` data, and an extensible `TibebAssetSupport` loader ready for future license-verified assets.
- **Packaging Tools Inspected:**
  - Oracle JDK `24.0.2` (`jpackage.exe`, `jdeps.exe`), Apache Maven `3.9.16` (`maven-shade-plugin` targeting `com.tibeb.app.Main` with `Enable-Native-Access: ALL-UNNAMED`), and Inno Setup `6.7.3` (`C:\Users\Administrator\AppData\Local\Programs\Inno Setup 6\ISCC.exe`) are installed and verified.

---

## 2. Layered GUI Architecture & Navigation (`com.tibeb.app` & `com.tibeb.ui`)

### Dependency & Separation Rules
- `com.tibeb.app` depends on `com.tibeb.persistence`, `com.tibeb.service`, and `com.tibeb.ui`.
- `com.tibeb.ui` depends **exclusively** on `com.tibeb.service` and read-only `com.tibeb.domain` models/views/exceptions (zero `java.sql.*`, zero direct DAO imports, zero JDBC connections, zero HTTP/network calls).
- Every mutating/admin operation continues to be guarded inside `com.tibeb.service` (`AuthService.requireAuthenticatedAdmin()`); UI hiding never substitutes for service authorization.

### `com.tibeb.app` Classes
1. `AppContext` (`AutoCloseable`) — wires `DatabaseManager`, `TransactionManager`, `BackupManager`, all `11` SQLite DAOs, `OfflinePassportQrFormatter`, and all `13` application services. Supports both production `%LOCALAPPDATA%\TIBEB` (`DatabaseManager.resolveDefaultDataDirectory()`) and custom `Path` directories for isolated automated tests and smoke runs.
2. `Main` — configures Swing uncaught exception handler, installs `TibebTheme`, initializes `AppContext`, prompts first-run Administrator creation if `authService.hasAnyAdministrator() == false`, opens `MainFrame` in **Visitor Mode** (or authenticated if admin chooses immediate sign-in during setup prompt), and registers JVM shutdown hook closing `AppContext`.

### `com.tibeb.ui` Infrastructure & Visual System
1. `TibebTheme` — FlatLaf `3.8` Light setup (`FlatLightLaf`) customized with:
   - Forest Green `#1B4332`, Deep Moss `#2D6A4F`, Heritage Gold `#C9A227`, Soft Gold Highlight `#F3E7C3`, Ivory `#FAF7F0`, Warm Parchment `#F2ECE0`, Charcoal Ink `#1F2421`, Muted Slate `#5C645E`, Alert Crimson `#9B2226`.
   - Shared factory helpers for cards, primary/secondary/danger buttons, section titles, formatted tables, monetary cell formatting, and `StatusBadgeRenderer`.
2. `TibebPatternBanner` & `TibebBrandIcon` — pure `Graphics2D` Ethiopian woven geometric diamond motifs and scalable crest emblem (also exported cleanly at build time to multi-size `TIBEB.ico` for `jpackage` / Inno Setup without external unverified images).
3. `TibebAssetSupport` — deterministic classpath resource resolver (`src/main/resources/assets/`) enforcing explicit asset-manifest/licensing hygiene before displaying any future optional Claude/Figma/SVG/PNG art.
4. `AsyncTaskRunner` & `UiErrorHandler` — executes all DB/QR/CSV/Backup work off the Event Dispatch Thread via `SwingWorker`, dispatches UI updates back on the EDT, logs errors through SLF4J/Logback to `%LOCALAPPDATA%\TIBEB\logs\tibeb.log`, and translates `ValidationException`, `AuthorizationException`, `DuplicateOrConflictException`, and `PersistenceException` into clear user-facing dialogs (auto-refreshing header/mode if an active session was invalidated).
5. `AnimatedSummaryBarChart` — smooth `javax.swing.Timer`-driven Java 2D summary chart visualizing read-only counts/ETB metrics strictly from `ReportService` output (zero invented formulas, clean timer stop on panel detach/dispose).

### Navigation Shell (`MainFrame`)
- **Top Header Bar:** `TibebPatternBanner` + brand emblem + mode badge (`Visitor Mode (Read-Only)` vs. `Administrator: <Full Name>`) + context button (**`Admin Sign In`** or **`Change Password`** / **`Return to Visitor Mode`**).
- **Left Sidebar Navigation (`CardLayout` workspace):**
  - **Public / Discovery Section (Always Visible):**
    - `Product Catalogue & Search` (`#8`)
    - `Product Story Access` (`#7`)
  - **Administration Section (Visible in Admin Mode; service-enforced on every action):**
    - `Artisans` (`#1`)
    - `Origins & Categories` (`#3`, `#10`)
    - `Products` (`#2`)
    - `Artisan Stories` (`#4`)
    - `Digital Identity & QR` (`#5`, `#6`)
    - `Sales & Product Records` (`#9`)
    - `Admin, Reports & Backup` (`#10`)
- **Bottom Status Bar:** Active mode indicator, active database directory notice (`Offline Local Storage`), and background operation indicator.

---

## 3. Mapping All 10 Approved Functionalities to GUI Workflows

| # | Approved Functionality | GUI Panel / Dialog | Phase 4 Service Calls | Key User Workflow & Rules Preserved |
| :-: | :--- | :--- | :--- | :--- |
| **#1** | Artisan Registration & Management | `ArtisansPanel` | `ArtisanService` | Table list, status filter (`All`/`ACTIVE`/`ARCHIVED`), auto-suggest code (`ART-YYYY-NNNN`), potential duplicate name+region confirmation (`findPotentialDuplicates`), edit, archive, reactivate, `ON DELETE RESTRICT` delete. |
| **#2** | Product Registration & Management | `ProductsPanel` | `ProductService`, `ArtisanService`, `CraftOriginService` | SKU suggest (`SKU-YYYY-NNNN`), Artisan & active Origin dropdowns, exact ETB input parsed via `MoneySantim.parseBoundedUnitPriceEtb`, explicit `ProductStatus` (`ACTIVE`/`UNAVAILABLE`/`ARCHIVED`), Option A artisan-lock error handling, unrelated edits allowed even if origin/category later archived. |
| **#3** | Craft Origin & Cultural Info | `OriginsAndCategoriesPanel` | `CraftOriginService`, `CraftCategoryService` | Two clean tabs: **Craft Origins** (Origin name, region, controlled Category dropdown, cultural background, traditional techniques, archive/reactivate/delete) and **Craft Categories** (add, rename, archive, reactivate via `#10`). |
| **#4** | Artisan Story Management | `ArtisanStoriesPanel` | `ArtisanStoryService`, `ArtisanService`, `ProductService` | Select Artisan, optional linked Product (validated `story.artisanId == product.artisanId`), `StoryType`, title & narrative editor, update/delete (blocks `CASCADE`, enforces Option A lock). |
| **#5** | Digital Product Identity | `DigitalIdentityQrPanel` | `DigitalIdentityService`, `ProductService` | Issue offline passport (`TIBEB-YYYY-NNNNNN` on `ACTIVE` products only), show live staleness indicator (`isSnapshotStale`), refresh snapshot, revoke/reactivate identity (`REVOKED` blocked on `ARCHIVED` product). |
| **#6** | QR Code Generation | `DigitalIdentityQrPanel` | `QrCodeService` | Live `360x360` UTF-8 ECC `M` ZXing `BufferedImage` preview for `IdentityStatus.ACTIVE` passports (blocks `REVOKED`), canonical 9-line payload inspector, PNG export dialog (`JFileChooser`). |
| **#7** | Product Story Access | `ProductStoryPanel` | `ProductStoryAccessService` | Always accessible in Visitor Mode. Search by **Passport Code** or **Product SKU** (or open directly from Catalogue row); renders full heritage view, artisan info, origin heritage, all stories, and clear `REVOKED` / archival status notice without dropping access to persisted records. |
| **#8** | Product Catalogue & Search | `CataloguePanel` | `CatalogueService` | Always accessible in Visitor Mode. Multi-criteria search (`keyword`, `Category`, `Origin`, `Region`, `Artisan`, `Status`), table display with ETB pricing & passport status badge, double-click / button jumps directly to `#7`. |
| **#9** | Sales & Product Records | `SalesPanel` | `SalesService`, `ProductService` | `ACTIVE` products selector only, auto-suggest reference (`SAL-YYYY-NNNN`), quantity (`1..1,000,000`), unit price ETB, live calculated total preview, explicit artisan earning (`<= total`), distribution channel, local sale date (no future dates), notes, append-only ledger (`All`/`RECORDED`/`VOIDED`), Void Sale modal requiring `voidReason`. |
| **#10** | Administrative Management & Reports | Header/Auth Dialogs + `AdminReportsPanel` | `AuthService`, `ReportService`, `CsvReportExporter`, `BackupService` | First-run admin creation (`>= 12`-char `PasswordPolicy`, zero hardcoded credentials, `310,000`-iteration PBKDF2), persistent 5-fail/15-min lockout UI, admin CRUD/deactivate/password change (`char[]` cleared in UI + service), 4 polymorphic reports with filter (`fromDate`, `toDate`, `SaleRecordStatus`), animated bar chart of existing metrics, CSV export (formula-neutralized), WAL-safe backup creation, and verified restore with immediate post-restore session revalidation in `MainFrame`. |

---

## 4. UI Design Asset Integration Strategy

1. **Zero Unlicensed / Invented Assets:** No stock Pinterest photos or unverified icons are bundled.
2. **Native Vector Cultural Framing:** `TibebPatternBanner` draws subtle, crisp Ethiopian geometric woven borders in `#1B4332`, `#C9A227`, and `#FAF7F0` along top headers/cards; `TibebBrandIcon` provides resolution-independent branding at `16/32/48/256 px`.
3. **Motion Graphics:** `AnimatedSummaryBarChart` uses `javax.swing.Timer` smooth easing transitions (`~300 ms`) on report/category metrics inside `#10 Reports` without altering any calculation, ensuring every timer halts when hidden/disposed.
4. **Drop-In Asset Ready:** `TibebAssetSupport` documents a clean classpath convention (`src/main/resources/assets/`) and requires a matching entry in `src/main/resources/assets/LICENSES.txt` before future Claude/Figma assets are shipped.

---

## 5. Phase 5 Testing Strategy

- **Unit & Integration UI Tests (`src/test/java/com/tibeb/app/`, `src/test/java/com/tibeb/ui/`):**
  - `AppContextLifecycleTest`: Verifies DB path initialization, schema migration, `hasAnyAdministrator()`, clean close, and `AppContext` isolation.
  - `TibebGuiWorkflowsTest`: Exercises `MainFrame`, `FirstAdminSetupDialog` / `AdminLoginDialog`, and all 9 workspace panels on the Swing EDT against temporary SQLite databases (no mocks of business logic), covering:
    - Visitor Mode default state, `#8` catalogue search filtering, `#7` story lookup.
    - First-admin creation & `PasswordPolicy` feedback, sign-in/out, wrong-password lockout alert, `char[]` clearing discipline.
    - End-to-end GUI CRUD across `#1`–`#6`, `#9`, `#10` including Option A lock surfacing, QR preview rendering & PNG file export, sales recording + void dialog + `[VOIDED]` ledger display, all 4 reports + animated chart + CSV export verification, admin account lifecycle, and backup + restore session revalidation refreshing navigation state.
  - Static boundary assertion verifying zero `java.sql.*`, DAO, or network imports in `com.tibeb.ui`.
- **Full Regression Suite:** `mvn clean test` on Oracle JDK `24.0.2` (must pass all existing `29` Phase 3/4 tests plus all new Phase 5 tests with `0` failures/errors/skipped).

---

## 6. Windows Executable (`.exe`) & Installer Strategy

1. **Executable JAR Verification:** Run `mvn clean package` -> produces `target/tibeb-desktop-1.0.0.jar` (`Main-Class: com.tibeb.app.Main`, `Enable-Native-Access: ALL-UNNAMED`). Verify runtime launch with `--enable-native-access=ALL-UNNAMED`.
2. **Module Discovery (`jdeps`):** Run `jdeps --multi-release 24 --ignore-missing-deps --print-module-deps target/tibeb-desktop-1.0.0.jar` to compute the minimal deterministic `--add-modules` runtime set for JDK 24 (`java.sql`, `java.desktop`, `java.naming`, `java.logging`, etc.).
3. **App Icon (`TIBEB.ico`):** Generate `installer/tibeb.ico` directly from `TibebBrandIcon` multi-resolution bitmap encoder so zero external icon copyright issues arise.
4. **Windows `.exe` Image (`jpackage`):** Run JDK 24 `jpackage --type app-image` outputting `target/app-image/TIBEB/TIBEB.exe` with `--java-options "--enable-native-access=ALL-UNNAMED"`, `--icon installer/tibeb.ico`, and trimmed jlinked runtime.
5. **Windows Installer (`Inno Setup 6.7.3`):** Create `installer/tibeb-installer.iss` compiled by `ISCC.exe` into `target/installer/TIBEB-Setup-1.0.0.exe` (`PrivilegesRequired=lowest`, installing cleanly to `{localappdata}\Programs\TIBEB`, desktop/Start Menu icons, uninstaller, zero network dependencies).
6. **Installed-Application Smoke Test:** Silently install `TIBEB-Setup-1.0.0.exe` to a clean verification directory, launch the installed `TIBEB.exe`, verify process startup, offline initialization of `%LOCALAPPDATA%\TIBEB\tibeb.db` & `tibeb.log` with zero exceptions, clean window termination, and clean uninstall.
