# Integration guide

| Integration | Current boundary and next change |
| --- | --- |
| SQLite | `DatabaseHelper` owns schema v3 and foreign keys. `SQLiteOperations` is the aggregate operational repository. Preserve constraints and add explicit upgrade steps before incrementing the schema. |
| SharedPreferences | `SessionManager` persists lightweight settings and remembers a local user ID. `LegacyMigration` handles the old private preferences and retains ambiguously owned records in quarantine. |
| GPS and Maps | `FusedPosition` supplies device measurements to `GeofenceValidator`. `GatelMap` uses osmdroid and OpenStreetMap tiles. Admin confirmation is required for real attendance. |
| Tracking | `SQLiteOperations.appendRoute` validates samples and stores real routes and distance in a single transaction. `TrackingProvider` supplies the legacy demo counters. |
| SensorManager | AndroidSensorProvider and SensorController implement lifecycle-bound sensor listeners and a bounded real sample buffer. Labels, charts and persisted evidence retain sample provenance. |
| CameraX and ML Kit | CameraController supplies permission-aware preview and capture. MlKitFaceVerifier counts faces, and AttendancePhotoStore retains a private UUID reference. Camera and detector provenance are independent. |
| CSV and media | Keep Storage Access Framework contracts and `ReportCsv`. Migrate legacy activity-result callbacks to Activity Result APIs and handle URI permission loss. |




## Phase 4

Phase 4 implements SensorManager via AndroidSensorProvider. Phase 5 reads SensorController.DeviceReadiness and persists capture-bound snapshots alongside independent camera and AI provenance.

## Phase 5

REAL selfie is the default. For emulator walkthroughs, debug settings allow explicitly labeled selfie simulation. Operational photos use CameraX, then the bundled ML Kit detector. Phase 5 preserves the separate image picker for profile and field activity. Release requires real evidence. Local release admin provisioning is a deployment concern. See [camera integration](CAMERA_INTEGRATION.md).

## Stabilization

Use the [release guide](RELEASE_GUIDE.md) for local deployment and the [test matrix](TEST_MATRIX.md) for regression boundaries. GPS and sensor measurements, the CameraX preview stream, ML Kit inference and SQLite writes retain independent lifecycle checks.
