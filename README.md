# GATEL · GeoAttend & Location Logger

GATEL Connected v2.0.0-rc.1 is an Android Mobile Programming final project in the ITS academic context. Workers record field attendance, routes, and activities through the connected server. Operators configure sites and review authorized evidence.

![Worker dashboard in the Android emulator](docs/presentation_assets/03-worker-dashboard.png)

## Features

- Server-backed worker registration and operator-provisioned administrator accounts; explicit local demo builds remain available for development.
- Foreground GPS, geofence validation, and OpenStreetMap markers and routes.
- Compose charts for accelerometer, ambient light, proximity, and gyroscope, plus shake-to-refresh and automatic theme.
- CameraX capture and bundled ML Kit face count, with separate private evidence for check-in and checkout.
- Account-scoped history, field activities, and CSV export through Android’s document picker.

## Build and run

Use Android Studio’s JDK, SDK platform 37, and Android 7.0 or newer. Run `gradlew.bat assembleDebug testDebugUnitTest lintDebug` and install the debug APK. Run Android instrumentation on a designated emulator. For a hardware demo, verify GPS, sensor, and selfie modes are REAL.

The demo credentials below are available only in the explicit legacy demo build (`-PgatelLegacyDemo=true`). The default debug build uses the configured connected API.

| Debug fixture | ID | Public demo password |
| --- | --- | --- |
| Worker | worker | demo123 |
| Local administrator | admin | demo123 |

Connected releases require a configured HTTPS API and a server-provisioned administrator. See the [user manual](docs/USER_MANUAL.md) and [release guide](docs/RELEASE_GUIDE.md).

## Technology and data

Java 17, Kotlin, XML, ViewBinding, Material Components, and Compose serve the UI. GatelActivity coordinates authentication, hardware, and repository boundaries. Connected operational records live in PostgreSQL; SQLite stores account-scoped cache and sensor diagnostics. The explicit local demo database is schema v5 and includes sensor-chart history. Attendance retains site snapshots and independent evidence provenance. See the [architecture](docs/diagrams/SYSTEM_ARCHITECTURE.mmd), [ERD](docs/diagrams/ERD.mmd), and [database notes](docs/DATABASE_DESIGN.md).

## Verification and limitations

See the Phase 8 report for v1.1.0 results. The v1.0.0 baseline passed 19 JVM and 13 emulator instrumentation tests. See the [final QA report](docs/FINAL_PROJECT_REPORT.md) and [test matrix](docs/TEST_MATRIX.md). ML Kit counts visible faces. Identity, liveness, and replay resistance are outside scope. OSM tile rendering requires a working network or cache. GPS validation operates independently. Connected data and administrator access are server-backed; only the explicit legacy demo stores operational records locally.

## Academic handover

- [Course mapping](docs/COURSE_MATERIAL_MAPPING.md)
- [Presentation handover](docs/PRESENTATION_HANDOVER.md)
- [Demo guide](docs/DEMO_GUIDE.md)
- [Screenshot index](docs/presentation_assets/ASSET_INDEX.md)
- [Editable Figma design](https://www.figma.com/design/kYKM2gE5SL1ZzWKk51Qv1O)

Map data credit belongs to OpenStreetMap contributors. The detector is provided by Google ML Kit. The public NASA test fixture is credited in the [AI notes](docs/AI_FACE_DETECTION.md).


## Antarmuka v1.1.0

Pekerja memakai Beranda, Aktivitas, Riwayat dan Profil. Diagnostik sensor ada di Profil. Aktivitas menggabungkan perjalanan dan catatan pekerjaan. Baca [spesifikasi revisi](docs/UI_UX_REVISION_SPEC.md) dan [laporan Phase 8](docs/PHASE_8_REPORT.md).


## GATEL Connected

The v2.0.0 release candidate connects Android to Express and PostgreSQL. Start with the [backend setup](docs/BACKEND_SETUP.md), [API contract](docs/API_DOCUMENTATION.md), and [Android connection guide](docs/ANDROID_BACKEND_INTEGRATION.md). See the [Phase 9 report](docs/PHASE_9_REPORT.md) for verified results, production restrictions and remaining acceptance tests. The v1.1.0 demo credentials above apply to the explicit local demo build only.

## backend-v2

This branch integrates the Android UI and app behavior with the existing Express/PostgreSQL backend. Connected operational data remains server-authoritative; account-scoped SQLite is used for cache, route retries, and sensor diagnostics. See [Phase 9](docs/PHASE_9_REPORT.md) for release-candidate limitations.
