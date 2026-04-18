# Parked

Parked is a specialized Android application designed for parking lot enforcement. It uses on-device (local, no cloud AI) Optical Character Recognition (OCR) to scan license plates and instantly cross-reference them against remote lists (CSV files) of allowed, visitors, and watched lists.

## Features

-   **Real-time License Plate Recognition**: Powered by Google ML Kit, the app identifies license plates through the camera feed with high speed and accuracy.
-   **Intelligent Search**: Automatically handles "confusable" characters (like '0' vs 'O' or '1' vs 'I') to minimize false negatives during database lookups.
-   **Multi-Site Management**: Support for managing multiple organizations and parking lots, each with its own configuration and databases.
-   **Offline First**: Synchronizes remote configurations and CSV databases to local storage, allowing for rapid lookups even in areas with poor connectivity.
-   **Visitor Tracking**: Visualizes visitor permits with time-based status indicators (Active, Upcoming, or Expired) and color-coded alerts for easy identification.
-   **Watched List Alerts**: Instant visual feedback when a scanned plate matches a licence plate in a list.
-   **Dynamic Configuration**: Entirely driven by a remote `config.ini` file, allowing administrators to update lot details, logos, and list URLs without app updates.

## Technical Architecture

-   **Language**: 100% Kotlin
-   **UI Framework**: Jetpack Compose (Modern, declarative UI)
-   **Navigation**: Jetpack Compose Navigation for seamless screen transitions.
-   **OCR**: Google ML Kit Text Recognition API.
-   **Camera**: CameraX for robust camera lifecycle management and image analysis.
-   **Networking**: OkHttp for efficient remote asset and database fetching.
-   **Local Storage**: SQLite (via a custom DatabaseHelper) for configuration persistence and local file caching.
-   **Concurrency**: Kotlin Coroutines and Flow for non-blocking I/O and background synchronization.

## Configuration Setup

The app expects a remote `config.ini` file at the root of the provided URL. The structure follows a standard INI format:

```ini
[metadata]
version=0.1.0

[organization]
organization_name=My Organization
organization_logo=logo.png
organization_banner=banner.png
orgnaization_color=#0000FF

[Main Lot]
allowed_list=allowed.csv
visitor_list=visitors.csv
watched_list=watched.csv
lot_logo=lot_logo.png
lot_color=#0000FF
```

### CSV Format Requirements

-   **Allowed/Watched Lists**: Must contain a header row with at least a `plate` column. An optional `note` column is supported.
-   **Visitor Lists**: Must contain `plate`, `from`, `to`, and `note` columns. Dates should be in ISO 8601 format or `yyyyMMdd'T'HHmmss'Z'Z`.

## Development

### Prerequisites

-   Android Studio Ladybug (or newer)
-   Android SDK 29+ (Target 36)
-   Physical device with a camera (for OCR testing)

### Getting Started

1.  Clone the repository.
2.  Open the project in Android Studio.
3.  Build and run on your device.
4.  Navigate to **Settings** and add a Site URL pointing to your `config.ini`.

## License

This project is licensed under the CC-BY-ND Licence - see the LICENCE file for details.
