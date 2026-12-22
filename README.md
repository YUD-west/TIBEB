# TIBEB — Ethiopian Artisan Digital Identity and Craft Storytelling Platform

TIBEB is a Java desktop application designed to give Ethiopian handmade craft products a recognizable digital identity connecting each product to its artisan, origin, materials, cultural background, and heritage stories, accessible offline via unique self-contained QR codes and the TIBEB desktop application.

## Approved Scope (10 Functionalities Only)

1. Artisan Registration and Management
2. Product Registration and Management
3. Craft Origin and Cultural Information
4. Artisan Story Management
5. Digital Product Identity
6. QR Code Generation (Offline Self-Contained QR Passport)
7. Product Story Access
8. Product Catalogue and Search
9. Sales and Product Records
10. Administrative Management and Reports

## Technology Stack

- **Language & Runtime:** Java 24 (Oracle JDK `24.0.2`)
- **Build Tool:** Apache Maven `3.9.16`
- **Desktop GUI:** Java Swing + FlatLaf `3.8` (Forest Green, Gold, Ivory, Ethiopian geometric motifs)
- **Persistence:** Embedded SQLite via `sqlite-jdbc` `3.54.1.0` + JDBC (`%LOCALAPPDATA%\TIBEB\tibeb.db`)
- **QR Code Engine:** ZXing `3.5.4` (`core` + `javase`)
- **Logging:** SLF4J `2.0.20` + Logback `1.6.8`
- **Testing:** JUnit Jupiter `6.1.3`
- **Windows Packaging:** JDK 24 `jpackage` + Inno Setup 6 (`6.7.3`)

## Project Structure

```text
TIBEB/
├── pom.xml
├── README.md
├── docs/
│   ├── ARCHITECTURE_AND_DECISIONS.md
│   └── DEVELOPMENT_LOG.md
├── installer/
└── src/
    ├── main/
    │   ├── java/com/tibeb/{app,domain,persistence,service,ui}/
    │   └── resources/
    └── test/
        └── java/com/tibeb/{domain,persistence,service}/
```

## Build Verification

```powershell
mvn -version
mvn test
```

## Running Standalone Shaded JAR vs. Packaged App

- **Packaged Windows App (`TIBEB.exe`):** Bundles its jlinked Java 24 + OpenJFX runtime under `runtime/`, so it runs standalone.
- **Standalone Shaded JAR (`target/tibeb-desktop-1.0.0.jar`):** Because `maven-shade-plugin` excludes `org.openjfx:*`, copy Windows OpenJFX runtime modules once and pass `--module-path` + `--add-modules`:

```powershell
mvn -q dependency:copy-dependencies "-DincludeGroupIds=org.openjfx" "-Dclassifier=win" "-DoutputDirectory=target/javafx-mods"
java --module-path target/javafx-mods --add-modules javafx.swing,javafx.media,javafx.controls --enable-native-access=ALL-UNNAMED -Dflatlaf.useNativeLibrary=false -jar target/tibeb-desktop-1.0.0.jar
```

## Documentation

- [Architecture & Engineering Decisions](docs/ARCHITECTURE_AND_DECISIONS.md)
- [Development Phase Log](docs/DEVELOPMENT_LOG.md)
