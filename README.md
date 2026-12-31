<p align="center">
  <img src="src/main/resources/assets/tibeb-logo.png" alt="TIBEB Official Logo" width="360" />
</p>

<h1 align="center">TIBEB — The Artisan's Story in Every Product</h1>

<p align="center">
  <img src="https://img.shields.io/badge/Java-24-ED8B00?style=flat-square&logo=openjdk&logoColor=white" alt="Java 24" />
  <img src="https://img.shields.io/badge/JavaFX-24-4285F4?style=flat-square" alt="JavaFX 24" />
  <img src="https://img.shields.io/badge/SQLite-WAL_Mode-003B57?style=flat-square&logo=sqlite&logoColor=white" alt="SQLite WAL" />
  <img src="https://img.shields.io/badge/Offline_QR-ZXing_3.5.4-2E7D32?style=flat-square" alt="ZXing QR" />
  <img src="https://img.shields.io/badge/Tests-48%2F48_Passing-2E7D32?style=flat-square" alt="48/48 Tests Passing" />
  <img src="https://img.shields.io/badge/License-MIT-A8321F?style=flat-square" alt="MIT License" />
</p>

<p align="center">
  <strong>TIBEB (ጥበብ)</strong> is an offline-first desktop archive connecting Ethiopian handmade crafts to their artisans, regional traditions, cultural stories, and verifiable QR passports.<br/>
  Built for workshops, exhibitions, and heritage preservation — <em>not an online marketplace or payment gateway</em>.
</p>

---

## Interface Showcase

<p align="center">
  <img src="docs/screenshots/home.png" alt="TIBEB Home Screen" width="92%" />
  <br/><sub><em>Home welcome screen featuring curated Ethiopian craft visuals, Ge'ez branding, and Ctrl+F smart lookup.</em></sub>
</p>

<table>
  <tr>
    <td width="50%" align="center">
      <img src="docs/screenshots/catalogue.png" alt="TIBEB Craft Catalogue" width="100%" /><br/>
      <sub><strong>Craft Catalogue & Filters (#8)</strong> — Category chips, card/table toggle, and multi-criteria search.</sub>
    </td>
    <td width="50%" align="center">
      <img src="docs/screenshots/story-access.png" alt="TIBEB Product Story Access" width="100%" /><br/>
      <sub><strong>Story Access (#7)</strong> — Offline passport/SKU verification, artisan biography, and maker narrative.</sub>
    </td>
  </tr>
  <tr>
    <td width="50%" align="center">
      <img src="docs/screenshots/passports-qr.png" alt="TIBEB QR Passports" width="100%" /><br/>
      <sub><strong>Digital Identity & QR (#5/#6)</strong> — Scannable 9-line ZXing QR code with SHA-256 verification.</sub>
    </td>
    <td width="50%" align="center">
      <img src="docs/screenshots/admin-reports.png" alt="TIBEB Admin Reports" width="100%" /><br/>
      <sub><strong>Admin Analytics & Backups (#10)</strong> — Polymorphic reports, live bar metrics, CSV export, and WAL backups.</sub>
    </td>
  </tr>
</table>

---

## Core Capabilities

| # | Module | Key Functionality |
|---|---|---|
| 1 | **Artisan Registry** | Unique artisan codes (`ART-YYYY-NNNN`), specialty tracking, experience years, duplicate checks, archive/reactivate |
| 2 | **Product Registry** | Handmade craft SKUs (`SKU-YYYY-NNNN`), exact `ETB`/`santim` integer pricing, status lifecycle, ownership locking |
| 3 | **Craft Origins** | Regional Ethiopian workshops, cultural background, traditional craft techniques (`ACTIVE` / `ARCHIVED`) |
| 4 | **Artisan Stories** | `BACKGROUND`, `TECHNIQUE`, and `HERITAGE` maker stories linked by artisan or specific product |
| 5 | **Digital Passports** | 1:1 offline craft identities (`TIBEB-YYYY-NNNNNN`) with canonical 9-line payload, SHA-256 hash & staleness detection |
| 6 | **Offline QR Codes** | Live ZXing (`3.5.4`) preview and PNG export for `ACTIVE` passports (`REVOKED` exports blocked cleanly) |
| 7 | **Story Access** | Visitor & admin lookup via Passport Code, SKU, or Catalogue click displaying provenance and heritage film |
| 8 | **Craft Catalogue** | Search & filter by keyword, category, origin, region, artisan, or status in Card Grid or 11-column Table views |
| 9 | **Sales Ledger** | Append-only `SAL-YYYY-NNNN` records, exact `santim` math, distribution channels, artisan earnings, `[VOIDED]` audits |
| 10 | **Admin & Backups** | `4` polymorphic reports (`ReportGenerator<T>`), formula-safe CSV export, account governance, `VACUUM INTO` backups |

---

## Offline Cultural Media Library

TIBEB ships completely self-contained with **`86` optimized craft photographs** and **`3` craft/heritage films** indexed in [media-manifest.json](src/main/resources/media/media-manifest.json):

- **All Major Ethiopian Crafts Represented:** Traditional Weaving (`ሽመና`), Pottery (`ሸክላ`), Wood Carving (`ቅርጻ ቅርጽ`), Metalwork & Crosses, Jewelry, Leatherwork (`የቆዳ ጥበብ`), Basketry (`ሰፌት / መሶብ`), Traditional Painting & Manuscripts, and the shared nationwide **Ethiopian Coffee Ceremony (`ቡና`)**.
- **Strict Category Isolation:** Product thumbnails match strictly within their own craft category using deterministic seed hashing, with manual refresh rotation and vector canvas fallbacks ([TibebVectorArt.java](src/main/java/com/tibeb/ui/fx/TibebVectorArt.java)).

---

## Architecture & OOP Design

```text
TIBEB/
├── src/main/java/com/tibeb/
│   ├── app/           # AppContext wiring & Main desktop bootstrap
│   ├── domain/        # BaseEntity, Person, Identifiable, Archivable, MoneySantim, records
│   ├── persistence/   # SQLite WAL DatabaseManager, SchemaMigrator, BackupManager, Dao<T, ID>
│   ├── service/       # Auth, optional Google OAuth PKCE, QR formatter, reports, media catalog
│   └── ui/fx/         # JavaFX 24 shell, CSS theme, fonts, Vector Art, 10 screen views
├── src/main/resources/
│   ├── assets/        # Official TIBEB logos & third-party LICENSES.txt
│   ├── db/            # SQLite schema.sql (v1) & migration_v2.sql (v2 accounts)
│   └── media/         # Bundled craft photography (<= 900px JPEG) & media-manifest.json
├── docs/              # Architecture notes, phase plans & UI screenshots
└── installer/         # JDK 24 jpackage & Inno Setup 6 Windows packaging scripts
```

- **Domain Modeling:** `BaseEntity` and `Person` (`abstract class`), multi-interface entities (`Identifiable`, `Archivable`), and exact immutable currency (`MoneySantim`, integer minor units).
- **Polymorphism & Repository Pattern:** Services depend on `Dao<T, ID>` interfaces and `ReportGenerator<T>` implementations (`RegisteredArtisansReport`, `RegisteredProductsReport`, `CraftCategoriesReport`, `SalesAndEarningsReport`).

---

## Quick Start & Build

### Prerequisites
- **JDK 24** (`JAVA_HOME` configured) & **Apache Maven 3.9+**
- **Inno Setup 6** (`ISCC.exe`, optional — required only to build the Windows `.exe` setup installer)

### Build & Run Tests
```powershell
mvn clean package
```
Builds the shaded artifact `target/tibeb-desktop-1.0.0.jar` and executes all **`48` automated JUnit 5 tests** against isolated temporary SQLite databases.

### Launch Desktop Application
```powershell
mvn -q dependency:copy-dependencies "-DincludeGroupIds=org.openjfx" "-Dclassifier=win" "-DoutputDirectory=target/javafx-mods"
java --module-path target/javafx-mods `
     --add-modules javafx.controls,javafx.graphics,javafx.base,javafx.media,javafx.swing `
     --enable-native-access=ALL-UNNAMED,javafx.graphics,javafx.media `
     --illegal-native-access=deny `
     -Dflatlaf.useNativeLibrary=false `
     -jar target/tibeb-desktop-1.0.0.jar
```

### Package Standalone Windows Installer
```powershell
powershell -ExecutionPolicy Bypass -File installer\build-windows-installer.ps1
```
Produces a self-contained app image at `target\app-image\TIBEB\TIBEB.exe` and per-user installer `target\installer\TIBEB-Setup-1.0.0.exe` (stores runtime data locally under `%LOCALAPPDATA%\TIBEB\`).

---

## Authentication, Security & Optional Google Sign-In

- **Zero Hardcoded Credentials:** First launch prompts to create an initial Administrator account or continue read-only as Visitor.
- **Role Separation:** Public registration always issues `AccountRole.USER` (read access + profile/password management); administrative mutations require `AccountRole.ADMIN` enforced in services.
- **Password Hardening:** `PBKDF2WithHmacSHA256` (`310,000` default iterations, 16-byte random salt, `8+` character policy, common-password rejection, `5`-attempt `15`-minute lockout).
- **Optional Google OAuth 2.0 (PKCE):** Disabled cleanly when unconfigured so TIBEB stays 100% offline. Deployers can supply a Google **Desktop App** Client ID via `TIBEB_GOOGLE_CLIENT_ID`, `-Dtibeb.google.clientId=...`, or an untracked `%LOCALAPPDATA%\TIBEB\google-oauth.properties` file. **Never commit OAuth secrets or `*.db` files.**

---

## Contributing & Licensing

- **Workflow & Standards:** Read [CONTRIBUTING.md](CONTRIBUTING.md) and [CODE_OF_CONDUCT.md](CODE_OF_CONDUCT.md) before opening pull requests (`mvn -o test` and `git diff --check` required). See architecture decisions in [docs/](docs).
- **Software License:** Original application code, logo assets, UI stylesheets, SQL schemas, and documentation are licensed under the **[MIT License](LICENSE)** (`Copyright (c) 2026 Yusuf Dergu`).
- **Fonts, Libraries & Media:** Bundled `OFL-1.1` fonts, third-party dependencies, owner-supplied craft archive media, and Wikimedia Commons photos retain their original terms documented in [src/main/resources/assets/LICENSES.txt](src/main/resources/assets/LICENSES.txt) and [media-manifest.json](src/main/resources/media/media-manifest.json).
