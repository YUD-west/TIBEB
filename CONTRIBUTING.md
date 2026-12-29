# Contributing to TIBEB

Thank you for your interest in contributing to **TIBEB — The Artisan's Story in Every Product**, an open-source university software engineering project built with Java 24, JavaFX 24, Maven, SQLite, and ZXing.

## Project Scope & Architecture Boundaries

Before opening a pull request or issue, please keep TIBEB's core design rules in mind:

- **10 Approved Functionalities Only:** TIBEB covers artisan registration, product registration, craft origins, artisan stories, offline digital product identity, QR passport generation, product story access, catalogue & search, append-only `ETB` (`santim`) sales records, and administration/reports.
- **Not an E-Commerce Storefront:** Do not propose payment processing, online shopping carts, or marketplace checkout flows.
- **Offline-First SQLite Storage:** All core data lives locally in SQLite (`WAL` mode, foreign keys and triggers enabled). Do not alter database schemas or business logic contracts without clear design discussion.
- **Role Separation:** Public registration grants strictly `USER` access; `ADMIN` routes and backend service checks must remain enforced in `AuthService` and the service layer.

## Branching Workflow

- `ui/javafx-rebuild` — Active JavaFX 24 UI and development branch (PR target for current UI/feature work).
- `main` — Stable baseline preserved cleanly.
- `feature/<short-topic>` or `fix/<short-topic>` — Create a focused branch off the active target branch for your changes.

## Local Development Setup

1. Install **JDK 24** (`24.0.2` or compatible) and **Apache Maven 3.9+**.
2. Clone the repository and switch to your working branch:
   ```powershell
   git clone https://github.com/YUD-west/TIBEB.git
   cd TIBEB
   git checkout ui/javafx-rebuild
   ```
3. Run the automated test suite (`45` JUnit 5 tests using isolated temporary databases):
   ```powershell
   mvn test
   # or offline once Maven dependencies are cached:
   mvn -o test
   ```

## Pull Request Checklist

1. Keep commits small, focused, and clearly named.
2. Run `mvn test` (or `mvn -o test`) and confirm all tests pass without skipping or weakening assertions.
3. Keep all GUI calls responsive by running database/service operations off the JavaFX Application Thread (`FxAsyncRunner`).
4. Run `git diff --check` and inspect `git status` to verify no trailing whitespace issues.
5. **Never commit** `.db`, `*-wal`, `*-shm`, `.env`, `google-oauth.properties`, OAuth client secrets, personal user data, or `target/` binaries.
6. Reference related issues in your pull request description using [the PR template](.github/pull_request_template.md).

Please also review and follow our [Code of Conduct](CODE_OF_CONDUCT.md).
