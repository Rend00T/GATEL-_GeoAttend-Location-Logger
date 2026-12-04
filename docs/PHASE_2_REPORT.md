# GATEL Phase 2 — working report

## Progress

- [x] Inspected Phase 1 code, Gradle configuration, and existing reports.
- [x] Added the seven-table SQLite schema and typed user, location, attendance, and activity models.
- [x] Switched the UI to SQLite-backed snapshots and asynchronous mutations.
- [x] Added local registration, password hashing, user ID session restoration, worker/admin restrictions, and debug-only credential seeding.
- [x] Preserved ambiguous legacy rows in private quarantine and removed the old password after migration.
- [x] Implemented attendance transactions, owned activity CRUD, persistent simulated route metrics, actual attendance summaries and CSV export.
- [x] Connected typed demonstration providers for location, face verdicts, sensors, and tracking metrics.
- [x] Verify final debug build, JVM tests, lint, and connected Android tests.
- [x] Verify worker attendance and admin location creation through the emulator UI.
- [x] Verify source-only handover archive, file hashes, excluded file classes and ZIP member CRCs.

The initial restricted baseline command failed because the Wrapper attempted network access and received `Permission denied: getsockopt`. The prior Phase 1 report was available for comparison. The previous source snapshot recorded 17 lint warnings. The final Phase 2 debug build and checks ran with the same Gradle/AGP versions after granting access to the installed toolchain.

## Executed verification

- `assembleDebug testDebugUnitTest lintDebug connectedDebugAndroidTest --offline` succeeded.
- JVM tests: 8 passed, 0 failures. Instrumentation on emulator-5556 (API 37): 3 passed, 0 failures. The connected run emitted an emulator console authentication diagnostic, but instrumentation was installed and executed.
- Android lint: 0 errors and 15 warnings. Remaining categories include localization, target SDK advisory, available BOM update, backup/data-extraction advisory, resource use, and view/overdraw diagnostics.
- All 51 resource route IDs match cases in the current renderer.
- Migration testing covered a valid legacy account, malformed quarantined content, repeated migration, clearing the plaintext credential and rejecting a duplicate account. The attendance transaction test injects an evidence failure and verifies rollback.

## Limitations and Phase 3

There is no import or ownership assignment UI for quarantined Phase 1 records. GPS, geofence inputs, maps, tracking samples, camera verdicts and sensors are still simulated. Case coverage does not include every route, every rotation, every font size, or the full API range. No release installation or admin provisioning UI was verified. Local sessions and the schedule clock rely on device integrity. Phase 3 should start with the typed location and tracking providers, valid site coordinates, real accuracy policy, and persisted samples in `location_logs`.

## Source changes

- Added `database/DatabaseHelper` and `LegacyMigration`, four typed models, the aggregate `OperationalRepository` and `SQLiteOperations`, `SessionManager`, `PasswordHasher`, `AuthService`, `AttendancePolicy`, `ReportCsv` and the demo provider contracts.
- Added debug and release `DemoAccounts` source sets, `PhaseTwoRulesTest`, `OperationalDatabaseTest`, and `MigrationAndTransactionTest`.
- Updated `GatelActivity.java`, `app/build.gradle`, and `.gitignore`. Removed obsolete `DemoStore.java`. The existing Gradle Wrapper, manifest and visual resources are retained.
- Updated the README, checklist, screen inventory, integration guide and project handover. Added database, architecture, and security documents and Phase 2 screenshots.

## Emulator UI evidence

The worker flow exercised login, invalid GPS and multi-face rejection, valid check-in, tracking start and pause, activity creation, checkout and detail. The admin flow exercised role transition and creation of a SQLite-backed site. A force-stop and fresh sign-in preserved the newly created site. The admin CSV flow saved a file through the document picker and verified its header, a completed row and the DEMO marker. The screenshots contain synthetic demo data only.

- [Worker home](screenshots/phase2-dashboard.png)
- [Simulated geofence](screenshots/phase2-geofence.png)
- [Completed attendance detail](screenshots/phase2-attendance.png)
- [Admin site list](screenshots/phase2-admin.png)