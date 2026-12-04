# Integration guide

| Integration | Current boundary and next change |
| --- | --- |
| SQLite | `DatabaseHelper` owns schema v2 and foreign keys. `SQLiteOperations` is the aggregate operational repository. Preserve constraints and add explicit upgrade steps before incrementing the schema. |
| SharedPreferences | `SessionManager` persists lightweight settings and remembers a local user ID. `LegacyMigration` handles the old private preferences and retains ambiguously owned records in quarantine. |
| GPS and Maps | `FusedPosition` supplies device measurements to `GeofenceValidator`. `GatelMap` uses osmdroid and OpenStreetMap tiles. Admin confirmation is required for real attendance. |
| Tracking | `SQLiteOperations.appendRoute` validates samples and stores real routes and distance in a single transaction. `TrackingProvider` supplies the legacy demo counters. |
| SensorManager | AndroidSensorProvider and SensorController implement lifecycle-bound sensor listeners and a bounded real sample buffer. Labels, charts and persisted evidence retain sample provenance. |
| CameraX and ML Kit | Replace the face provider and Canvas preview with permission-aware capture and face-count verification. Use a retained local evidence URI and record the actual verification source. Face presence alone cannot establish identity. |
| CSV and media | Keep Storage Access Framework contracts and `ReportCsv`. Migrate legacy activity-result callbacks to Activity Result APIs and handle URI permission loss. |

Phase 5 should connect CameraX and ML Kit through a separate evidence source.


## Phase 4

Phase 4 implements SensorManager via AndroidSensorProvider. Phase 5 can read SensorController.DeviceReadiness and attach captured sensor snapshots to separately sourced CameraX and ML Kit outputs. Use a clear privacy policy for photo evidence.
