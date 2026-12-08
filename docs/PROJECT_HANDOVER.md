# GATEL project handover

## Current implementation

GATEL uses the original Java/Kotlin Android project and 51 routes across nine modules. SQLite persists local accounts, site settings, attendances, activity evidence and tracking in SQLite. Both worker and supervisor roles operate on the same Android installation. Worker records are isolated by authenticated SQLite user ID.

| Status | Scope |
| --- | --- |
| Implemented | Local user registration, login, preferences and remember-me, account-scoped profile and history, supervisor site management and archive, transactional check-in and checkout, activity CRUD for an active session, date and status filtering, attendance statistics and CSV export |
| Implemented in Phase 3 | Real GPS, conservative geofence, OpenStreetMap and foreground route logging |
| Simulated | Explicit debug modes for GPS, selfie and sensor output |
| Implemented in Phase 5 | CameraX, on-device ML Kit face count and authorized historical photo evidence |
| Future | Production administrator provisioning and remote authentication |

## Toolchain

Gradle Wrapper 9.6.0, AGP 9.4.1, Kotlin Compose plugin 2.2.10, Java source/target 17, Android compile API 37.0, target API 35 and minimum API 24. Direct UI dependencies are Material Components 1.14.0, ConstraintLayout 2.2.2 and Compose BOM 2025.08.00, with Compose UI and Material 3 under the BOM. Tests use JUnit 4.13.2, AndroidX Test Runner 1.7.0 and AndroidX Test JUnit extension 1.3.0.

## Source organization

- Root Gradle Groovy configuration and `gradle/wrapper/` bootstrap the build.
- `app/src/main` contains the manifest, Java and Kotlin classes in `com.gatel.app` and resources under `res/`.
- `AuthActivity` is the launcher. Internal `MainActivity` and `ContentFragment` host worker and supervisor screens. `GatelActivity` handles the shared UI, navigation and asynchronous snapshot rendering.
- `database/`, `models/`, `repositories/`, `services/`, `session/`, `security/` and `providers/` contain operational code. `FieldGraphic` draws simulated maps and guide art. `SensorChart.kt` hosts the existing Compose chart.
- `app/src/debug` seeds debug fixtures. `app/src/release` defines the release no-seed implementation.
- `app/src/test` contains JVM rule, password and CSV tests. `app/src/androidTest` contains SQLite, registration, account isolation, migration and rollback tests.
- `docs/` contains design, Figma route inventory, handover, reports and screenshots.

See [architecture](ARCHITECTURE.md) for UI/data boundaries, [database design](DATABASE_DESIGN.md) for the seven tables and version 3 migration, [security](SECURITY.md) for account and migration semantics, [screen inventory](SCREEN_INVENTORY.md) for exact route IDs and [Phase 2 report](PHASE_2_REPORT.md) for executed checks.

See [Phase 3 report](PHASE_3_REPORT.md) for executed checks and [OpenStreetMap setup](OPENSTREETMAP_SETUP.md) for emulator setup.


## Phase 4

Phase 4 adds AndroidSensorProvider, SensorController, timestamped Compose charts, and transactional sensor evidence while retaining schema v2. See [Phase 4 report](PHASE_4_REPORT.md) and [sensor integration](SENSOR_INTEGRATION.md).

## Phase 5 current implementation

CameraX 1.7.0 supplies preview and explicit JPEG capture. Bundled ML Kit Face Detection 16.1.7 validates one detected face on device. SQLite version 3 retains separate GPS, camera, AI and sensor provenance. Private photos are reviewed by their workers or local admins. Face recognition and liveness are outside scope. See [verification results](PHASE_5_REPORT.md) and [file lifecycle](PHOTO_EVIDENCE_DESIGN.md).

## Stabilization

Fresh databases support exclusive local admin setup. The existing seven-table schema remains version 3. Camera capture readiness follows preview streaming. The QA report and device acceptance guide record the remaining validation steps. See [QA results](PHASE_6_REPORT.md) and [physical testing](PHYSICAL_DEVICE_TESTING.md).

## Penyerahan v1.0.0

Gunakan [laporan akhir](FINAL_PROJECT_REPORT.md), [manual](USER_MANUAL.md), [diagram](diagrams/README.md), dan [handover presentasi](PRESENTATION_HANDOVER.md). Fitur dibekukan untuk penyerahan akademik.
