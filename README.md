# TIBEB — Ethiopian Artisan Digital Identity and Craft Storytelling Platform

> **TIBEB — The artisan's story in every product.**

TIBEB (`ጥበብ`) is an offline-first Java 24 & JavaFX 24 desktop application built as an open-source university engineering project to give Ethiopian handmade crafts a verifiable digital identity linking every registered product to its artisan, regional craft origin, cultural heritage context, and maker narrative.

TIBEB is a provenance, storytelling, offline QR passport, catalogue, and craft-guild sales recordkeeping desktop platform. **It is not an online e-commerce marketplace or payment gateway.**

---

## Table of Contents

- [What Problem TIBEB Addresses](#what-problem-tibeb-addresses)
- [Approved Scope (10 Functionalities)](#approved-scope-10-functionalities)
- [Technology Stack](#technology-stack)
- [Project Structure](#project-structure)
- [Development Setup & Build Instructions](#development-setup--build-instructions)
- [Windows Installation Instructions](#windows-installation-instructions)
- [First-Run Administrator Setup](#first-run-administrator-setup)
- [Normal User Registration & Authentication](#normal-user-registration--authentication)
- [Optional Google OAuth Configuration](#optional-google-oauth-configuration)
- [Testing Instructions](#testing-instructions)
- [Verified v1.0.0 Release Status](#verified-v100-release-status)
- [Public Development & Contribution Guidelines](#public-development--contribution-guidelines)
- [Security & Responsible Disclosure](#security--responsible-disclosure)
- [Licensing](#licensing)

---

## What Problem TIBEB Addresses

Traditional Ethiopian crafts—handwoven cotton textiles (`ሽመና`), pottery (`ሽክላ`), basketry (`ስፌት`), wood carving (`ቅርጻ ቅርጽ`), metalwork, jewelry, leatherwork, and traditional painting—frequently lose attribution, origin history, and cultural context once items leave workshops for local markets, exhibitions, museums, or exporters. At the same time, workshops and craft associations often operate without continuous internet access or structured offline tools to issue verifiable craft documentation and maintain accurate `ETB` (`santim`) sales logs.

TIBEB solves this locally on desktop by:

- Storing artisans, craft origins, products, heritage stories, digital passports, and sales records in an embedded SQLite database (`WAL` mode with strict foreign-key and trigger enforcement).
- Generating compact, self-contained offline ZXing QR passports (`<= 850` bytes, NFC-normalized UTF-8, SHA-256 payload checksum) readable without any internet connection or remote server.
- Enforcing strict service-layer role separation between read-only visitors, registered ordinary users (`USER`), and administrators (`ADMIN`).

---

## Approved Scope (10 Functionalities)

1. **Artisan Registration and Management** — Register artisans (`ART-YYYY-NNNN` codes), duplicate-check warnings, edit profiles, archive/reactivate, and filter by status.
2. **Product Registration and Management** — Register handmade craft items (`SKU-YYYY-NNNN`), track materials and exact `ETB`/`santim` pricing, manage `ACTIVE` / `UNAVAILABLE` / `ARCHIVED` statuses, and preserve artisan ownership integrity once stories or sales exist.
3. **Craft Origin and Cultural Information** — Document workshops/regions, cultural background, and traditional techniques (`ACTIVE` / `ARCHIVED`).
4. **Artisan Story Management** — Author `BACKGROUND`, `TECHNIQUE`, and `HERITAGE` stories scoped either to an artisan generally or to a specific craft product.
5. **Digital Product Identity** — Issue 1:1 offline craft passports (`TIBEB-YYYY-NNNNNN`) for `ACTIVE` products with canonical 9-line payloads, SHA-256 checksums, staleness detection, snapshot refresh, and `ACTIVE` / `REVOKED` lifecycle controls.
6. **QR Code Generation** — Render live offline QR previews and export PNG QR codes via ZXing (`3.5.4`, ECC `M`) for `ACTIVE` passports (`REVOKED` exports blocked).
7. **Product Story Access** — Look up verified crafts by Passport Code (`TIBEB-YYYY-NNNNNN`), Product SKU (`SKU-YYYY-NNNN`), or from Catalogue selection, showing status banners, origin heritage, artisan attribution, and narratives.
8. **Product Catalogue and Search** — Search and filter crafts by keyword, region, product status, craft category, origin, or artisan, switching cleanly between card grid and full table views.
9. **Sales and Product Records** — Record append-only `ETB` sales (`SAL-YYYY-NNNN`) for `ACTIVE` products using exact 64-bit integer `santim` arithmetic, distribution channels (`TOURIST`, `MUSEUM`, `EXPORTER`, `LOCAL_SHOP`, `OTHER`), explicit artisan earnings, and audited `[VOIDED]` voiding.
10. **Administrative Management and Reports** — Manage craft categories (`9` seeded defaults plus custom categories), generate `4` polymorphic summary/audit reports with formula-safe CSV export, view registered normal user status and manage admin accounts, and run WAL-safe `VACUUM INTO` backups and verified restores.

---

## Technology Stack

- **Language & Runtime:** Java 24 (Oracle JDK `24.0.2`, `maven.compiler.release = 24`)
- **Primary Desktop GUI:** JavaFX `24.0.2` (`javafx-controls`, `javafx-graphics`, `javafx-base`, `javafx-media`, `javafx-swing`) with bundled OFL fonts (`Cormorant Garamond`, `Hanken Grotesk`, `Noto Sans Ethiopic`), vector canvas artwork, and [tibeb.css](src/main/resources/com/tibeb/ui/fx/tibeb.css)
- **Legacy Swing / Utility Layer:** FlatLaf `3.8` + legacy Swing panels retained under `com.tibeb.ui` alongside shared icon/packaging helper `TibebBrandIcon`
- **Build & Shading:** Apache Maven `3.9.16` (`maven-shade-plugin` `3.6.2` building shaded JAR targeting `com.tibeb.app.Main` with `org.openjfx:*` supplied as modular Windows runtime jars)
- **Database:** Embedded SQLite via `sqlite-jdbc` `3.54.1.0` (`WAL` journal mode, `PRAGMA foreign_keys = ON`, schema version `2`)
- **QR Generation:** ZXing `3.5.4` (`com.google.zxing:core` and `com.google.zxing:javase`)
- **Logging & Testing:** SLF4J `2.0.20`, Logback `1.6.8`, JUnit Jupiter `6.1.3`
- **Windows Packaging:** JDK 24 `jdeps` + `jpackage` app-image and Inno Setup `6.7.3` (`TIBEB-Setup-1.0.0.exe`)

---

## Project Structure

```text
TIBEB/
├── pom.xml
├── README.md
├── .gitignore
├── TIBEB_AUDIT.md
├── docs/
│   ├── ARCHITECTURE_AND_DECISIONS.md
│   ├── DEVELOPMENT_LOG.md
│   ├── PHASE_2_DATABASE_ARCHITECTURE.md
│   ├── PHASE_2_OOP_AND_GUI_ARCHITECTURE.md
│   ├── PHASE_4_IMPLEMENTATION_PLAN.md
│   └── PHASE_5_IMPLEMENTATION_PLAN.md
├── installer/
│   ├── build-windows-installer.ps1
│   ├── tibeb-installer.iss
│   └── tibeb.ico
└── src/
    ├── main/
    │   ├── java/com/tibeb/
    │   │   ├── app/          # Main entry point & AppContext wiring
    │   │   ├── domain/       # Entities, enums, MoneySantim, view records, exceptions
    │   │   ├── persistence/  # DatabaseManager, SchemaMigrator, BackupManager, DAOs
    │   │   ├── service/      # Auth, Google OAuth/OIDC, QR, catalogue, sales, reports
    │   │   └── ui/
    │   │       ├── *.java    # Legacy Swing panels & shared TibebBrandIcon helper
    │   │       └── fx/       # JavaFX 24 shell, screens, dialogs, vector art, fonts
    │   └── resources/
    │       ├── assets/       # LICENSES.txt for bundled fonts & media
    │       ├── com/tibeb/ui/ # JavaFX CSS & OFL font binaries
    │       ├── db/           # schema.sql (v1 baseline) & migration_v2.sql (v2 accounts)
    │       ├── videos/       # Bundled offline craft media asset
    │       └── logback.xml
    └── test/
        ├── java/com/tibeb/{app,domain,persistence,service,ui,ui/fx}/
        └── resources/logback-test.xml
```

---

## Development Setup & Build Instructions

### Prerequisites

- **JDK 24** (`24.0.2` or compatible Java 24 JDK on `JAVA_HOME` / `PATH`)
- **Apache Maven 3.9+** (`mvn` on `PATH`)
- **Inno Setup 6** (`ISCC.exe`, required only if compiling `TIBEB-Setup-1.0.0.exe`)

### Compile, Test, and Build the Shaded JAR

```powershell
mvn clean package
```

Output JAR: `target/tibeb-desktop-1.0.0.jar` (`maven-shade-plugin` excludes `org.openjfx:*` modules so JavaFX loads cleanly from the module path).

### Run Directly from the Built JAR (Windows)

```powershell
mvn -q dependency:copy-dependencies "-DincludeGroupIds=org.openjfx" "-Dclassifier=win" "-DoutputDirectory=target/javafx-mods"
java --module-path target/javafx-mods `
     --add-modules javafx.controls,javafx.graphics,javafx.base,javafx.media,javafx.swing `
     --enable-native-access=ALL-UNNAMED,javafx.graphics,javafx.media `
     --illegal-native-access=deny `
     -Dflatlaf.useNativeLibrary=false `
     -jar target/tibeb-desktop-1.0.0.jar
```

### Build the Standalone Windows App-Image and Setup Installer

```powershell
powershell -ExecutionPolicy Bypass -File installer\build-windows-installer.ps1
```

This runs `mvn clean package`, copies Windows OpenJFX `24.0.2` modules, discovers runtime JDK modules with `jdeps`, builds `target\app-image\TIBEB\TIBEB.exe` via `jpackage`, and compiles `target\installer\TIBEB-Setup-1.0.0.exe` via Inno Setup 6.

---

## Windows Installation Instructions

1. **Install via Setup Executable:** Run `TIBEB-Setup-1.0.0.exe`.
   - Installs per-user into `%LOCALAPPDATA%\Programs\TIBEB` (`PrivilegesRequired=lowest` — no Windows administrator prompt required).
   - Optional verification before installing:
     ```powershell
     Get-FileHash .\TIBEB-Setup-1.0.0.exe -Algorithm SHA256
     ```
2. **Portable App-Image Option:** You can also launch `target\app-image\TIBEB\TIBEB.exe` directly; its bundled JDK 24 + JavaFX 24 runtime lives under `runtime\`.
3. **Database Location:** Local application data and backups are stored under `%LOCALAPPDATA%\TIBEB\` on Windows (`tibeb.db`, `backups\`, `logs\`) or `~/.tibeb/` on other platforms.
4. **Uninstall:** Use Windows **Installed Apps** or run `unins000.exe` inside the installation directory. Uninstalling removes application binaries and shortcuts while keeping your local data in `%LOCALAPPDATA%\TIBEB\` untouched unless manually removed.

---

## First-Run Administrator Setup

- TIBEB ships with an empty operational database (`9` standardized `craft_categories` rows only) and **no hardcoded default username or password**.
- On initial startup (when zero administrators exist), a modal **First-Run Administrator Setup** dialog prompts for:
  - **Full Name**
  - **Email Address**
  - **Password** (minimum **8 characters**, with show/hide toggles, common-password / simple-sequence / character-repeat / email-reuse checks, and confirmation match)
- You can either create the initial administrator account immediately or click **Continue as visitor** to explore **Home**, **Catalogue**, and **Product Story Access** read-only.
- Passwords are hashed locally with `PBKDF2WithHmacSHA256` (`310,000` default iterations, 16-byte random salt, constant-time verification). `5` consecutive failed sign-in attempts trigger a persistent `15`-minute account lockout.

---

## Normal User Registration & Authentication

- Visitors can click **Create Account** to register a standard **`USER`** account (`Full Name`, valid `Email Address`, and 8+ character password with confirmation).
- Duplicate emails are rejected case-insensitively.
- Signed-in **`USER`** accounts can:
  - Browse **Home**, **Catalogue**, and **Product Story Access**.
  - View/update their name and email (**Account** dialog) and update their password (**Password** dialog).
  - Sign out cleanly back to Visitor Mode.
- **Strict Role Separation:** Public registration always assigns `AccountRole.USER`, never grants management privileges, keeps the `Manage` menu and admin sidebar routes inaccessible, and enforces admin checks in the backend service layer.
- Signed-in administrators can inspect registered users and toggle account `ACTIVE`/`INACTIVE` state under **Admin & Reports → Registered Users** without any role-promotion capability.

---

## Optional Google OAuth Configuration

Google Sign-In is **completely optional**. When no Google OAuth Client ID is configured, TIBEB operates 100% offline with email/password authentication and hides/disables Google sign-in prompts cleanly.

When enabled by a deployer, TIBEB implements **Google OAuth 2.0 / OIDC Authorization Code Flow with PKCE (`S256`)** via the user's system browser, a temporary local loopback listener (`http://127.0.0.1:<port>/callback`), and cryptographic RS256 ID-token signature and claim verification (`iss`, `aud`, `azp`, `exp`, `nonce`, `sub`, verified email). **Never commit OAuth client credentials or secrets to Git.**

### Setup for Deployers

1. In Google Cloud Console, create an OAuth 2.0 Client ID of application type **Desktop app** (loopback `127.0.0.1` redirects on an ephemeral port are supported for native Desktop clients).
2. Configure **one** of the following untracked runtime sources on the target machine:
   - **Environment variables:**
     ```powershell
     $env:TIBEB_GOOGLE_CLIENT_ID = "<your-desktop-client-id>"
     # Optional if your OAuth client configuration requires sending a client secret during code exchange:
     $env:TIBEB_GOOGLE_CLIENT_SECRET = "<optional-client-secret>"
     ```
   - **JVM properties:** `-Dtibeb.google.clientId=...` (and optional `-Dtibeb.google.clientSecret=...`)
   - **Local untracked properties file** at `%LOCALAPPDATA%\TIBEB\google-oauth.properties`:
     ```properties
     clientId=<your-desktop-client-id>
     ```

---

## Testing Instructions

Run the complete automated JUnit 5 suite (online or offline):

```powershell
mvn test
# or offline after dependencies are cached:
mvn -o test
```

The test suite runs with `--enable-native-access=ALL-UNNAMED --illegal-native-access=deny` across isolated temporary databases and never modifies your real `%LOCALAPPDATA%\TIBEB\tibeb.db` file. Coverage spans:

- Exact `MoneySantim` arithmetic and overflow bounds (`MoneySantimTest`)
- SQLite schema triggers, foreign-key constraints, CRUD queries, SQL script splitting, and WAL-safe backup/restore (`SchemaAndTriggersTest`, `DaoCrudAndQueryTest`, `SqlScriptSplitterTest`, `BackupAndRestoreTest`)
- PBKDF2 hashing/benchmarking, lockout protection, ordinary account registration, role separation, and mocked Google OIDC verification (`AuthServiceAndSecurityTest`, `AccountAndGoogleAuthTest`)
- Canonical QR formatting, staleness checks, ZXing PNG round-trip decode, reporting, and CSV formula sanitization (`QrCanonicalizationAndServiceTest`, `RegistrySalesAndReportServiceTest`)
- End-to-end JavaFX 24 shell, Home, Catalogue, Story Access, Admin screens, dialogs, legacy workflows, and `AppContext` lifecycle (`AppContextLifecycleTest`, `TibebFx*Test`, `TibebGuiWorkflowsTest`)

---

## Verified v1.0.0 Release Status

- **Verified Windows Installer:** `TIBEB-Setup-1.0.0.exe` (`53,083,793` bytes)
- **Installer SHA-256 Checksum:**
  ```text
  62F437C86243E37F36A99FDC5AC624C4EF5E2937C0623202EE60E624F871DB79
  ```
- **Packaged Executable (`target\app-image\TIBEB\TIBEB.exe`, `498,176` bytes) SHA-256:**
  ```text
  A49E769B863708F82D934F6B12E9856139DF197DFA37062F6F66C2AF25B3EB85
  ```
- **Verification Summary (Built from commit `9ac0a145f61fec1ae8c4ff6adc4fb95e72124117`):**
  - `45/45` automated JUnit tests passed during clean packaging (`Failures: 0, Errors: 0, Skipped: 0`).
  - `jpackage` app-image and Inno Setup `6.7.3` installer compilation succeeded.
  - Packaged `TIBEB.exe` smoke tests passed with Google OAuth unconfigured (first-run admin setup, artisan/origin/product/story creation, live QR passport issuance & PNG export eligibility, clean shutdown & reopen without re-prompting first-run setup, persisted Catalogue & Story Access lookup, ordinary user registration & `USER` vs `ADMIN` role separation).
  - Silent Windows installation (`/VERYSILENT`), installed `TIBEB.exe` startup/SQLite initialization/exit, and silent uninstallation (`unins000.exe`) passed on an isolated directory and isolated `LOCALAPPDATA`.

---

## Public Development & Contribution Guidelines

TIBEB is developed openly as a continuous university software engineering project with the following branch workflow:

- `main` — Stable, reviewed project baseline.
- `ui/javafx-rebuild` — Current JavaFX 24 UI rebuild and account-management branch.
- `feature/*` — Topic branches for incremental bug fixes and approved enhancements.
- Use **Pull Requests** to review major changes before merging into `main`, write clear commits describing what changed and why, preserve branch history cleanly (avoid force-pushes), and keep changes aligned with the 10 approved functionalities and offline SQLite architecture.

Before submitting a pull request:

1. Read [CONTRIBUTING.md](CONTRIBUTING.md) and our [Code of Conduct](CODE_OF_CONDUCT.md).
2. Run `mvn -o test` and verify all tests pass.
3. Confirm `git status` and `git diff --check` contain no `.db`, `.db-wal`, `.db-shm`, `google-oauth.properties`, `.env`, `target/`, or temporary QA files.

---

## Security & Responsible Disclosure

- **Never commit** local SQLite databases (`*.db`, `*-wal`, `*-shm`), backup archives, `.env` files, or `google-oauth.properties` / OAuth client secrets.
- **No plaintext secrets:** All local passwords use PBKDF2-HMAC-SHA256 (`310,000` iterations) with per-account random salts; `google_oauth` tokens/secrets are never persisted in source code or logs.
- **Reporting vulnerabilities:** If you discover a security or authentication issue, please avoid posting exploit details or real user data in public issues. Contact the repository maintainer (`YUD-west`) directly through GitHub with steps to reproduce cleanly on an isolated database.

---

## Licensing

TIBEB's original application source code, tests, JavaFX stylesheet, custom geometric vector artwork/icons, SQL schema scripts, installer configuration, and project documentation are licensed under the **[MIT License](LICENSE)** (`Copyright (c) 2026 Yusuf Dergu`).

Third-party libraries, bundled fonts, and bundled media retain their own original licenses and notices and are **not** relicensed under the MIT License:

- **Bundled Fonts (`src/main/resources/com/tibeb/ui/fonts/`):** `CormorantGaramond-SemiBold.ttf`, `CormorantGaramond-SemiBoldItalic.ttf`, `HankenGrotesk-Regular.ttf`, `HankenGrotesk-Medium.ttf`, `HankenGrotesk-SemiBold.ttf`, and `NotoSansEthiopic-Bold.ttf` are licensed under the **SIL Open Font License 1.1 (`OFL-1.1`)** (see [src/main/resources/assets/LICENSES.txt](src/main/resources/assets/LICENSES.txt)).
- **Curated Ethiopian Craft Photographs (`src/main/resources/media/`):** The 30 bundled photographs (resized to max `900px` JPEG for offline display) remain under their original Wikimedia Commons licenses (**Public Domain**, **`CC0 1.0`**, **`CC BY 2.0`**, **`CC BY 4.0`**, **`CC BY-SA 2.0`**, **`CC BY-SA 3.0`**, and **`CC BY-SA 4.0`**) and are **not** relicensed under the MIT License. Resized adaptations of **`CC BY-SA`** photographs remain licensed strictly under their respective ShareAlike terms with full creator credits, source URLs, license URLs, and modification notices tracked in [src/main/resources/media/media-manifest.json](src/main/resources/media/media-manifest.json) and [src/main/resources/assets/LICENSES.txt](src/main/resources/assets/LICENSES.txt).
- **Bundled Video Asset (`src/main/resources/videos/cultural-heritage/tibeb-bg-1080.mp4`):** Supplied by the project owner for offline heritage preview; **not covered by the MIT License**. Per [src/main/resources/assets/LICENSES.txt](src/main/resources/assets/LICENSES.txt), the project owner retains responsibility for verifying third-party distribution rights prior to external redistribution.
- **Third-Party Libraries (`pom.xml`):**
  - OpenJFX `24.0.2` (`javafx-base`, `javafx-controls`, `javafx-graphics`, `javafx-media`, `javafx-swing`) & bundled JDK `24.0.2` runtime (`runtime/legal/`): **GPLv2 with Classpath Exception (`GPLv2+CE`)**
  - FlatLaf `3.8`, SQLite JDBC (`org.xerial:sqlite-jdbc` `3.54.1.0`), ZXing (`core` & `javase` `3.5.4`), and JCommander `1.85`: **Apache License 2.0 (`Apache-2.0`)**
  - `jai-imageio-core` `1.4.0`: **BSD 3-Clause License (with nuclear disclaimer)**
  - SLF4J `2.0.20` (`slf4j-api`): **MIT License**
  - Logback `1.6.8` (`logback-classic`, `logback-core`): **Dual `EPL-2.0` / `LGPL-2.1-only`**
  - JUnit Jupiter `6.1.3` (`test` scope): **Eclipse Public License 2.0 (`EPL-2.0`)**
