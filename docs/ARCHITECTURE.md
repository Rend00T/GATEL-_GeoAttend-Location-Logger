# GATEL Phase 2 architecture

AuthActivity and MainActivity continue to use GatelActivity and ContentFragment. Routes remain string IDs from A01 through I06. The layout, role-specific navigation, ListView/ArrayAdapter and Compose sensor chart are retained.

`GatelActivity` builds views, holds route and verification state, and owns a main-thread display snapshot. A process-wide serial executor initializes storage, restores sessions, hashes credentials, applies mutations and builds snapshots. The UI receives typed data through `OperationalRepository.Snapshot`. Returning callbacks check whether the Activity was destroyed or finished.

`SQLiteOperations` implements the aggregate repository contract. Worker snapshots are scoped by authenticated user ID. Admin snapshots cover local worker attendance, activity detail and sites. Repository mutations verify the current active account and appropriate role. `DatabaseHelper` is application-context scoped and turns on foreign keys. `AuthService` manages registration, password verification and authenticated user lookup separately from operational mutations.

`SessionManager` keeps an in-process user ID for regular sessions. Enabling remember-me also persists the ID and remembered identifier. Each authenticated repository operation checks that the SQLite user is still active. The cached UI role comes from that lookup.

`AttendancePolicy` handles freshness, nonnegative duration and punctuality. For an overnight shift, times up to the next-day checkout are interpreted on the next-day side of the window. Live route counters use elapsed realtime when the segment started in the current process. After process restart, the persisted wall timestamp is used with a nonnegative 24-hour cap. Changes to interval checkpoint the previous segment before applying the new one.

`DemoVerification`, `SensorProvider`, and `TrackingProvider` supply typed demo results. `ReportCsv` formats an authorized snapshot and mitigates spreadsheet formula prefixes. The Storage Access Framework supplies the export destination and document image URIs. See [database design](DATABASE_DESIGN.md) and [integration guide](INTEGRATION_GUIDE.md).

## Phase 3 changes

FusedPosition owns device location callbacks and cancellation. GeofenceValidator evaluates quality and measured distance. GatelMap contains the OpenStreetMap presentation. The Activity binds requests to the current screen and binds tracking to the current attendance and segment. SQLite independently rechecks typed verification against authoritative coordinates and persists route statistics and evidence in transactions. Real GPS replay is separate from face and sensor simulations.


## Phase 4

Sensor feedback uses screen-scoped SensorEventListener subscriptions with an independent light subscription for automatic theme. A bounded controller feeds Java labels and Compose charts. The evidence write shares the existing attendance transaction.

## Phase 5 capture dependencies

GatelActivity owns the screen workflow and delegates capture to CameraController. AttendancePhotoStore normalizes private JPEGs. MlKitFaceVerifier produces immutable FaceEvidence for the specific image and operation. SQLiteOperations revalidates VerificationAttempt and applies attendance, sensor and file commitments. Authorized AttendanceEvidence drives G02, I06 and source-aware CSV. GPS and OpenStreetMap remain separate.

## Stabilization boundaries

A05 can host first-install setup without a new Activity or screen ID. InitialAdminSetup owns the transactional enrollment rule. CameraController releases preview and camera observers per generation. SQLiteOperations serializes reconciliation with writers and updates in-memory checkout tracking after finalization.

## Diagram penyerahan

[Arsitektur dan alur Mermaid](diagrams/README.md) mencakup Activity, repository, penyimpanan, GPS, sensor, kamera dan inferensi lokal.
