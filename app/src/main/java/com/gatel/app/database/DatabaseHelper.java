package com.gatel.app.database;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

public final class DatabaseHelper extends SQLiteOpenHelper {
    private static DatabaseHelper instance;

    public static synchronized DatabaseHelper get(Context context) {
        if (instance == null) instance = new DatabaseHelper(context.getApplicationContext());
        return instance;
    }

    private DatabaseHelper(Context context) { super(context, "gatel.db", null, 5); }

    @Override public void onConfigure(SQLiteDatabase db) {
        db.setForeignKeyConstraintsEnabled(true);
    }

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE users (id INTEGER PRIMARY KEY, identifier TEXT NOT NULL UNIQUE COLLATE NOCASE,"
                + " full_name TEXT NOT NULL, email TEXT NOT NULL, password_hash BLOB NOT NULL, password_salt BLOB NOT NULL,"
                + " password_algorithm TEXT NOT NULL, password_iterations INTEGER NOT NULL CHECK(password_iterations > 0),"
                + " role TEXT NOT NULL CHECK(role IN ('worker','admin')), profile_image_uri TEXT,"
                + " is_active INTEGER NOT NULL DEFAULT 1 CHECK(is_active IN (0,1)), created_at INTEGER NOT NULL, updated_at INTEGER NOT NULL)");
        db.execSQL("CREATE TABLE locations (id INTEGER PRIMARY KEY, name TEXT NOT NULL, address TEXT NOT NULL,"
                + " latitude REAL NOT NULL CHECK(latitude BETWEEN -90 AND 90), longitude REAL NOT NULL CHECK(longitude BETWEEN -180 AND 180),"
                + " radius_meters INTEGER NOT NULL CHECK(radius_meters > 0), check_in_time TEXT NOT NULL, check_out_time TEXT NOT NULL,"
                + " late_tolerance_minutes INTEGER NOT NULL CHECK(late_tolerance_minutes BETWEEN 0 AND 180),"
                + " is_active INTEGER NOT NULL CHECK(is_active IN (0,1)), created_by INTEGER REFERENCES users(id),"
                + " is_sample INTEGER NOT NULL DEFAULT 0, created_at INTEGER NOT NULL, updated_at INTEGER NOT NULL)");
        db.execSQL("CREATE TABLE attendances (id INTEGER PRIMARY KEY, user_id INTEGER NOT NULL REFERENCES users(id),"
                + " location_id INTEGER NOT NULL REFERENCES locations(id), location_name_snapshot TEXT NOT NULL,"
                + " latitude_snapshot REAL NOT NULL, longitude_snapshot REAL NOT NULL, radius_snapshot INTEGER NOT NULL,"
                + " schedule_snapshot TEXT NOT NULL, check_in_at INTEGER NOT NULL, check_out_at INTEGER,"
                + " attendance_status TEXT NOT NULL CHECK(attendance_status IN ('IN_PROGRESS','COMPLETED','CANCELLED')),"
                + " punctuality_status TEXT NOT NULL CHECK(punctuality_status IN ('ON_TIME','LATE','UNKNOWN')),"
                + " duration_seconds INTEGER NOT NULL DEFAULT 0 CHECK(duration_seconds >= 0),"
                + " tracking_duration_seconds INTEGER NOT NULL DEFAULT 0, tracking_state TEXT NOT NULL DEFAULT 'stopped'"
                + " CHECK(tracking_state IN ('stopped','running','paused')), tracking_started_at INTEGER,"
                + " tracking_accumulated_seconds INTEGER NOT NULL DEFAULT 0, tracking_distance_meters REAL NOT NULL DEFAULT 0,"
                + " tracking_point_count INTEGER NOT NULL DEFAULT 0, tracking_interval_seconds INTEGER NOT NULL DEFAULT 5,"
                + " data_source TEXT NOT NULL CHECK(data_source IN ('DEMO','REAL')), created_at INTEGER NOT NULL, updated_at INTEGER NOT NULL,"
                + " UNIQUE(id,user_id), CHECK(check_out_at IS NULL OR check_out_at >= check_in_at))");
        db.execSQL("CREATE UNIQUE INDEX one_open_attendance ON attendances(user_id) WHERE attendance_status='IN_PROGRESS'");
        db.execSQL("CREATE INDEX attendance_user_date ON attendances(user_id,check_in_at DESC)");
        db.execSQL("CREATE TABLE activities (id INTEGER PRIMARY KEY, user_id INTEGER NOT NULL REFERENCES users(id),"
                + " attendance_id INTEGER NOT NULL, title TEXT NOT NULL, category TEXT NOT NULL, description TEXT NOT NULL,"
                + " photo_uri TEXT, latitude REAL, longitude REAL, location_name_snapshot TEXT NOT NULL,"
                + " created_at INTEGER NOT NULL, updated_at INTEGER NOT NULL,"
                + " FOREIGN KEY(attendance_id,user_id) REFERENCES attendances(id,user_id))");
        db.execSQL("CREATE INDEX activity_attendance ON activities(attendance_id,user_id,created_at)");
        db.execSQL("CREATE TABLE location_logs (id INTEGER PRIMARY KEY, attendance_id INTEGER NOT NULL REFERENCES attendances(id),"
                + " latitude REAL NOT NULL, longitude REAL NOT NULL, accuracy_meters REAL, recorded_at INTEGER NOT NULL,"
                + " source TEXT NOT NULL CHECK(source IN ('DEMO','REAL')))");
        db.execSQL("CREATE INDEX log_attendance ON location_logs(attendance_id,recorded_at)");
        db.execSQL("CREATE TABLE attendance_evidence (id INTEGER PRIMARY KEY, attendance_id INTEGER NOT NULL REFERENCES attendances(id),"
                + " evidence_type TEXT NOT NULL CHECK(evidence_type IN ('CHECK_IN','CHECK_OUT')), latitude REAL, longitude REAL,"
                + " distance_meters REAL NOT NULL, location_accuracy_meters REAL, location_valid INTEGER NOT NULL,"
                + " face_count INTEGER NOT NULL, face_valid INTEGER NOT NULL, photo_path_or_uri TEXT,"
                + " verification_source TEXT NOT NULL CHECK(verification_source IN ('DEMO','REAL')), captured_at INTEGER NOT NULL,"
                + " UNIQUE(attendance_id,evidence_type))");
        db.execSQL("CREATE TABLE sensor_snapshots (id INTEGER PRIMARY KEY, attendance_evidence_id INTEGER NOT NULL REFERENCES attendance_evidence(id),"
                + " sensor_type TEXT NOT NULL CHECK(sensor_type IN ('ACCELEROMETER','GYROSCOPE','LIGHT','PROXIMITY')),"
                + " x REAL, y REAL, z REAL, scalar_value REAL, unit TEXT, availability_status TEXT NOT NULL,"
                + " data_source TEXT NOT NULL CHECK(data_source IN ('DEMO','REAL')), recorded_at INTEGER NOT NULL)");
        db.execSQL("CREATE INDEX snapshot_evidence ON sensor_snapshots(attendance_evidence_id)");
        upgradeTo2(db);
        upgradeTo3(db);
        upgradeTo4(db);
        upgradeTo5(db);
        sample(db, "Departemen Teknologi Informasi ITS", -7.2813, 112.7946);
        sample(db, "Perpustakaan ITS", -7.2806, 112.7952);
        com.gatel.app.services.InitialAdminSetup.initializeFreshDatabase(db);
    }

    private static void sample(SQLiteDatabase db, String name, double lat, double lon) {
        long now = System.currentTimeMillis();
        db.execSQL("INSERT INTO locations(name,address,latitude,longitude,radius_meters,check_in_time,check_out_time,"
                + "late_tolerance_minutes,is_active,is_sample,created_at,updated_at) VALUES(?,?,?,?,100,'07:30','17:00',10,1,1,?,?)",
                new Object[]{name, "Sukolilo, Surabaya", lat, lon, now, now});
    }

    @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion<1 || newVersion>5 || oldVersion>=newVersion)
            throw new IllegalStateException("Missing database migration " + oldVersion + " → " + newVersion);
        if (oldVersion<2 && newVersion>=2) upgradeTo2(db);
        if (oldVersion<3 && newVersion>=3) upgradeTo3(db);
        if (oldVersion<4 && newVersion>=4) upgradeTo4(db);
        if (oldVersion<5 && newVersion>=5) upgradeTo5(db);
    }

    private static void upgradeTo2(SQLiteDatabase db) {
        db.execSQL("ALTER TABLE locations ADD COLUMN coordinate_confirmed_at INTEGER");
        db.execSQL("ALTER TABLE locations ADD COLUMN coordinate_confirmed_by INTEGER REFERENCES users(id)");
        db.execSQL("ALTER TABLE attendances ADD COLUMN tracking_source TEXT NOT NULL DEFAULT 'DEMO' CHECK(tracking_source IN ('DEMO','REAL'))");
        db.execSQL("ALTER TABLE attendances ADD COLUMN route_segment INTEGER NOT NULL DEFAULT 0");
        db.execSQL("ALTER TABLE attendances ADD COLUMN tracking_started_elapsed INTEGER");
        db.execSQL("ALTER TABLE attendance_evidence ADD COLUMN location_source TEXT NOT NULL DEFAULT 'DEMO' CHECK(location_source IN ('DEMO','REAL'))");
        db.execSQL("ALTER TABLE attendance_evidence ADD COLUMN face_source TEXT NOT NULL DEFAULT 'DEMO' CHECK(face_source IN ('DEMO','REAL'))");
        db.execSQL("ALTER TABLE attendance_evidence ADD COLUMN location_measured_at INTEGER");
        db.execSQL("ALTER TABLE attendance_evidence ADD COLUMN face_measured_at INTEGER");
        db.execSQL("ALTER TABLE attendance_evidence ADD COLUMN mock_location INTEGER DEFAULT 0");
        db.execSQL("ALTER TABLE attendance_evidence ADD COLUMN attempt_id TEXT");
        db.execSQL("CREATE UNIQUE INDEX evidence_attempt ON attendance_evidence(attempt_id) WHERE attempt_id IS NOT NULL");
        db.execSQL("ALTER TABLE location_logs ADD COLUMN segment_id INTEGER NOT NULL DEFAULT 0");
        db.execSQL("ALTER TABLE location_logs ADD COLUMN elapsed_nanos INTEGER");
        db.execSQL("CREATE INDEX accepted_route_order ON location_logs(attendance_id,source,id)");
        db.execSQL("ALTER TABLE activities ADD COLUMN location_measured_at INTEGER");
        db.execSQL("ALTER TABLE activities ADD COLUMN location_source TEXT CHECK(location_source IN ('DEMO','REAL'))");
    }

    private static void upgradeTo3(SQLiteDatabase db) {
        db.execSQL("ALTER TABLE attendance_evidence ADD COLUMN camera_source TEXT NOT NULL DEFAULT 'DEMO' CHECK(camera_source IN ('DEMO','REAL'))");
        db.execSQL("ALTER TABLE attendance_evidence ADD COLUMN capture_id TEXT");
        db.execSQL("ALTER TABLE attendance_evidence ADD COLUMN photo_captured_at INTEGER");
        db.execSQL("ALTER TABLE attendance_evidence ADD COLUMN photo_requested_at INTEGER");
        db.execSQL("ALTER TABLE attendance_evidence ADD COLUMN face_processed_at INTEGER");
        db.execSQL("ALTER TABLE attendance_evidence ADD COLUMN photo_sha256 TEXT");
        db.execSQL("CREATE UNIQUE INDEX evidence_capture ON attendance_evidence(capture_id) WHERE capture_id IS NOT NULL");
    }

    private static void upgradeTo4(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE sensor_history (id INTEGER PRIMARY KEY, user_id INTEGER NOT NULL REFERENCES users(id),"
                + " sensor_type TEXT NOT NULL CHECK(sensor_type IN ('ACCELEROMETER','GYROSCOPE','LIGHT','PROXIMITY')),"
                + " x REAL, y REAL, z REAL, scalar_value REAL,"
                + " availability_status TEXT NOT NULL CHECK(availability_status IN "
                + "('AVAILABLE','WAITING','UNAVAILABLE','REGISTRATION_FAILED','PAUSED','STALE')),"
                + " data_source TEXT NOT NULL CHECK(data_source IN ('DEMO','REAL')), recorded_at INTEGER NOT NULL,"
                + " elapsed_nanos INTEGER NOT NULL, accuracy INTEGER NOT NULL, segment INTEGER NOT NULL)");
        db.execSQL("CREATE INDEX sensor_history_user_time ON sensor_history(user_id,recorded_at,id)");
    }

    private static void upgradeTo5(SQLiteDatabase db) {
        db.execSQL("ALTER TABLE activities ADD COLUMN photo_added_at INTEGER");
    }
}
