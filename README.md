# GATEL

**GeoAttend & Location Logger** helps workers record local field attendance and activities. Phase 3 adds foreground GPS, OpenStreetMap and a route logger to the existing account-scoped SQLite data. A same-device supervisor can configure locations and review authorized local attendance.

## Run the debug build

1. Open the root in Android Studio. Use the IDE's JDK, Android SDK Platform 37.0 and an Android API 24+ device.
2. Run `gradlew.bat assembleDebug testDebugUnitTest lintDebug`. Use `connectedDebugAndroidTest` with a test emulator.
3. Install the debug APK or launch the app from Android Studio. Register a local worker or use a debug fixture.

| Debug fixture | ID | Public demo password |
| --- | --- | --- |
| Worker | `worker` | `demo123` |
| Same-device supervisor | `admin` | `demo123` |

Release builds do not seed these accounts. Checking **Ingat saya** persists authentication across process restarts after validating the user against SQLite. Without it, sign-in lasts for the current app process.

The native project uses Java, Kotlin, XML, Material Components, ViewBinding, Compose and SQLiteOpenHelper. The 51 route IDs and the Figma design are retained. The debug build supports real device GPS, measured geofence validation and route logging, plus an explicit GPS demo mode. The four optional device sensors use the Android Sensor Framework by default. Phase 5 uses CameraX and bundled on-device ML Kit to capture and count faces. Check-in and checkout keep separate private evidence. OpenStreetMap requires no map API key.

## Review

- [Phase 4 verification](docs/PHASE_4_REPORT.md)
- [Sensor setup and lifecycle](docs/SENSOR_INTEGRATION.md)
- [OpenStreetMap setup](docs/OPENSTREETMAP_SETUP.md)
- [Phase 3 verification](docs/PHASE_3_REPORT.md)
- [Editable Figma design](https://www.figma.com/design/kYKM2gE5SL1ZzWKk51Qv1O)
- [Project handover](docs/PROJECT_HANDOVER.md)
- [Architecture](docs/ARCHITECTURE.md)
- [Database design](docs/DATABASE_DESIGN.md)
- [Local security](docs/SECURITY.md)
- [Screen inventory](docs/SCREEN_INVENTORY.md)
- [Integration guide](docs/INTEGRATION_GUIDE.md)
- [Phase 2 verification](docs/PHASE_2_REPORT.md)
- [Development checklist](docs/CHECKLIST.md)

### Phase 5

- [Verification report](docs/PHASE_5_REPORT.md)
- [Camera integration](docs/CAMERA_INTEGRATION.md)
- [ML Kit and controlled fixtures](docs/AI_FACE_DETECTION.md)
- [Private photo evidence](docs/PHOTO_EVIDENCE_DESIGN.md)

## Stabilization and device acceptance

The fresh local administrator setup is documented in the [release guide](docs/RELEASE_GUIDE.md). See the [QA report](docs/PHASE_6_REPORT.md), [test matrix](docs/TEST_MATRIX.md) and [physical-device checklist](docs/PHYSICAL_DEVICE_TESTING.md).
