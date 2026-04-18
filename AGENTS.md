# Agent Instructions & Project Context

This file provides critical context for AI agents working on the **Parked** Android application.

## Project Overview
**Parked** is an Android application designed for managing parking lot access and monitoring. It allows organizations to configure multiple parking lots, each with its own set of allowed plates, visitor lists, and watched lists.

## Core Architectural Context

### Configuration Formats
- **HOCON (Primary):** The project is transitioning to HOCON (Human-Optimized Config Object Notation) using the `com.typesafe:config` library. 
  - Implementation: `com.hanfastolfe.parked.config.HcnParser`
  - Version Support: `0.1.0`
- **INI (Legacy/Compatibility):** Basic INI support is maintained for backward compatibility.
  - Implementation: `com.hanfastolfe.parked.config.IniParser` (in `IniParser.kt`)
- **CSV (Data Lists):** Plate lists (allowed, visitors, watched) are provided via CSV files.
  - Implementation: `com.hanfastolfe.parked.config.CsvParser`

### Data Models
Key models are defined in `com.hanfastolfe.parked.Models.kt`:
- `Site`: Represents the remote server/base URL and credentials.
- `OrganizationConfig`: Root configuration containing organization metadata and a list of `ParkingLot` objects.
- `ParkingLot`: Specific lot configuration including URLs for CSV lists, logo, and theme color.

### Important Implementation Details
- **Parser Location:** All parsing logic is located in the `com.hanfastolfe.parked.config` package.
- **Dependency Management:** The project uses Version Catalogs (`libs.versions.toml`) for most dependencies, but some specific libraries like `com.typesafe:config:1.4.3` are currently declared directly in `app/build.gradle.kts`.
- **UI Framework:** Built with Jetpack Compose.
- **Camera/OCR:** Uses CameraX and ML Kit for license plate recognition.

## Guidelines for Changes
1. **Model Consistency:** Always check `Models.kt` before modifying parsers or UI components. The constructors for `ParkingLot` and `OrganizationConfig` have specific parameter orders.
2. **URL Resolution:** When parsing configuration paths, use the `resolveUrl` logic found in the parsers to ensure relative paths are correctly appended to the `Site` base URL.
3. **Error Handling:** Parsers should log errors using `android.util.Log` and return `null` or empty lists rather than throwing exceptions when encountering malformed data.
4. **HOCON Schema:** When updating `HcnParser.kt`, ensure `ROOT_SCHEMA` and `LOT_SCHEMA` are updated to reflect any new required configuration keys.

## Recent Refactoring
- `Parser.kt` was split into `IniParser.kt` and `CsvParser.kt`.
- `HcnParser.kt` was introduced for HOCON support.
- Package `com.hanfastolfe.parked.config` was created to house all parsing logic.
