# GATEL database design

SQLiteOpenHelper opens app-private `gatel.db`, schema version 4, with foreign keys enabled. Primary keys are SQLite INTEGER row IDs. Timestamps are epoch milliseconds. UI and CSV timestamps use Asia/Jakarta.

```mermaid
erDiagram
    USERS ||--o{ ATTENDANCES : owns
    USERS o|--o{ LOCATIONS : configures
    LOCATIONS ||--o{ ATTENDANCES : referenced_by
    ATTENDANCES ||--o{ ACTIVITIES : contains
    USERS ||--o{ ACTIVITIES : owns
    ATTENDANCES ||--o{ LOCATION_LOGS : records
    ATTENDANCES ||--o{ ATTENDANCE_EVIDENCE : verifies
    ATTENDANCE_EVIDENCE ||--o{ SENSOR_SNAPSHOTS : measures
    USERS ||--o{ SENSOR_HISTORY : records
```

| Table | Main fields and types | Constraints and keys |
| --- | --- | --- |
| users | Identifier, name, email, role, algorithm and photo URI are TEXT. Hash and salt are BLOB. Iterations, active and timestamps are INTEGER. | Case-insensitive unique identifier, worker/admin role, active flag. |
| locations | Name, address and shift times are TEXT. Coordinates are REAL. Radius, tolerance, active/sample flags and timestamps are INTEGER. | Bounded latitude/longitude, positive radius, tolerance 0–180, nullable creator FK. Application validates shift format and radius 20–500 m. |
| attendances | User and location IDs; wall timestamps, durations, interval and count are INTEGER. Coordinates and distance are REAL. Location and schedule snapshots, lifecycle, punctuality, tracking state and source are typed through TEXT values. | User/location FKs, one in-progress session per user via partial unique index, composite unique key on id and user, checkout cannot predate check-in. |
| activities | Owner and attendance IDs and timestamps are INTEGER. Title, category, description, photo URI and location snapshot are TEXT. Coordinates are nullable REAL. | Composite FK on attendance and user ensures matching ownership. Closed-session activity changes are rejected. |
| location_logs | Attendance ID and timestamp are INTEGER. Coordinates and accuracy are REAL. Source is TEXT. | Attendance FK, source constraint. Records accepted REAL route points and their segment ID. |
| attendance_evidence | Attendance ID, face count, verdict flags and timestamp are INTEGER. Distance, accuracy and coordinates are REAL. Type, source and optional photo URI are TEXT. | Unique attendance/evidence type, attendance FK, DEMO/REAL source. Phase 3 stores measured coordinates, accuracy and provenance for real GPS and a separate demo face result. |
| sensor_snapshots | Evidence ID and timestamp are INTEGER. Axis and scalar readings are nullable REAL. Type, unit, availability and source are TEXT. | Evidence FK, enumerated sensor types and DEMO/REAL source. Stores Phase 4 snapshots. |
| sensor_history | User ID, timestamp, elapsed time, accuracy and segment are INTEGER. Axis and scalar readings are nullable REAL. Type, availability and source are TEXT. | User FK, enumerated sensor types and DEMO/REAL source. Stores account-scoped sensor-chart points sampled at the chart's 200 ms interval. |

Indexes cover attendance by user and check-in, activity by session and owner, location logs by session and time, sensor snapshots by evidence, and sensor history by user and time. Sample ITS locations carry `is_sample=1`. Verify their coordinates before using real GPS.

## Transaction and migration behavior

Check-in and checkout persist attendance changes with evidence in one transaction. Location edits and archival retain previous location snapshots. The v1 to v2 migration adds columns and indexes. An unknown upgrade fails without dropping tables.

Phase 1 has no reliable record owner. Its existing operational data stays in the original app-private preferences as quarantine, with no path from active repository queries. Phase 2 copies lightweight settings and migrates one compatible registered worker by hashing its password in a transaction. Reserved identifiers, conflicts and incompatible credentials require re-registration or a future reset workflow. The old plaintext key and role are removed after processing. Account insertion checks identifier existence before retry and the legacy marker prevents reprocessing. Quarantined raw records are never parsed, even if malformed.

Parameterized query examples for a repository caller with an already validated worker identity:

```sql
SELECT id, check_in_at FROM attendances
WHERE user_id = ? AND attendance_status = 'IN_PROGRESS';

SELECT id, title FROM activities
WHERE user_id = ? AND attendance_id = ?
ORDER BY created_at DESC;
```

## Version 2 migration SQL

```sql
ALTER TABLE locations ADD COLUMN coordinate_confirmed_at INTEGER;
ALTER TABLE locations ADD COLUMN coordinate_confirmed_by INTEGER REFERENCES users(id);
ALTER TABLE attendances ADD COLUMN tracking_source TEXT NOT NULL DEFAULT 'DEMO' CHECK(tracking_source IN ('DEMO','REAL'));
ALTER TABLE attendances ADD COLUMN route_segment INTEGER NOT NULL DEFAULT 0;
ALTER TABLE attendances ADD COLUMN tracking_started_elapsed INTEGER;
ALTER TABLE attendance_evidence ADD COLUMN location_source TEXT NOT NULL DEFAULT 'DEMO' CHECK(location_source IN ('DEMO','REAL'));
ALTER TABLE attendance_evidence ADD COLUMN face_source TEXT NOT NULL DEFAULT 'DEMO' CHECK(face_source IN ('DEMO','REAL'));
ALTER TABLE attendance_evidence ADD COLUMN location_measured_at INTEGER;
ALTER TABLE attendance_evidence ADD COLUMN face_measured_at INTEGER;
ALTER TABLE attendance_evidence ADD COLUMN mock_location INTEGER DEFAULT 0;
ALTER TABLE attendance_evidence ADD COLUMN attempt_id TEXT;
CREATE UNIQUE INDEX evidence_attempt ON attendance_evidence(attempt_id) WHERE attempt_id IS NOT NULL;
ALTER TABLE location_logs ADD COLUMN segment_id INTEGER NOT NULL DEFAULT 0;
ALTER TABLE location_logs ADD COLUMN elapsed_nanos INTEGER;
CREATE INDEX accepted_route_order ON location_logs(attendance_id,source,id);
ALTER TABLE activities ADD COLUMN location_measured_at INTEGER;
ALTER TABLE activities ADD COLUMN location_source TEXT CHECK(location_source IN ('DEMO','REAL'));
```

DEMO defaults preserve existing evidence and route provenance. No table is dropped or regenerated. Sample sites keep their coordinates and remain unconfirmed until an admin acts.


## Phase 4

Phase 4 retains schema v2. Each check-in/check-out evidence ID can receive one row per supported sensor in its transaction. Missing samples store NULL numeric fields and their availability. Historical rows retain their original source.

## Version 3 migration

Additive v2 to v3 migration adds camera_source with DEMO default, capture_id, photo_captured_at, photo_requested_at, face_processed_at and photo_sha256. The partial unique capture ID index applies to new non-null IDs. Fresh install and v1 upgrades pass through the existing v2 schema evolution. Legacy rows retain references and gain no fabricated image or capture time. attendances.data_source continues to reflect GPS mode. See [photo and transaction boundaries](PHOTO_EVIDENCE_DESIGN.md).

## Version 4 migration

The additive v3 to v4 migration creates `sensor_history` for account-scoped sensor-chart samples. Samples are stored only for the signed-in account; existing attendance evidence snapshots and historical rows are unchanged. Fresh installs and v1/v2 upgrades apply the migration chain without dropping tables.

## Initial device setup

SQLite application_id marks databases created by the current app as eligible for first setup. Provisioning requires an empty users table and atomically clears the marker after inserting the administrator. Existing databases keep their prior zero marker. No table or schema-version change is required. Fixture tests cover integrity_check and foreign_key_check.

## ERD penyerahan

[ERD Mermaid SQLite v4](diagrams/ERD.mmd) menampilkan kolom hasil DDL dan migrasi. Database dan aturan migrasi dipertahankan pada v1.0.0.
