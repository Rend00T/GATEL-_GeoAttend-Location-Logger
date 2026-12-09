package com.gatel.app;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import com.gatel.app.database.DatabaseHelper;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public final class VersionTwoMigrationTest {
    @Test public void preservesVersionOneRowsAndMarksEvidenceAsDemo() {
        verifyUpgrade(true);
    }

    @Test public void chainsVersionOneToVersionFive() {
        verifyUpgrade(false);
    }

    private void verifyUpgrade(boolean throughVersionTwo) {
        Context context = ApplicationProvider.getApplicationContext();
        String name = "v1-fixture-"+java.util.UUID.randomUUID()+".db";
        try {
            try (SQLiteOpenHelper helper=new V1(context,name)) {
                SQLiteDatabase db=helper.getWritableDatabase();
                db.execSQL("INSERT INTO users(id,identifier,full_name,email,password_hash,password_salt,password_algorithm,password_iterations,role,created_at,updated_at) VALUES(1,'fixture','Fixture','fixture@example.test',X'0011',X'1100','fixture',1,'worker',1,1)");
                db.execSQL("INSERT INTO attendances(id,user_id,location_id,location_name_snapshot,latitude_snapshot,longitude_snapshot,radius_snapshot,schedule_snapshot,check_in_at,attendance_status,punctuality_status,data_source,created_at,updated_at) VALUES(1,1,1,'Fixture',0,0,100,'07:00',1,'IN_PROGRESS','UNKNOWN','DEMO',1,1)");
                db.execSQL("INSERT INTO activities(id,user_id,attendance_id,title,category,description,location_name_snapshot,created_at,updated_at) VALUES(1,1,1,'Fixture','Survei','Fixture','Fixture',1,1)");
                db.execSQL("INSERT INTO attendance_evidence(id,attendance_id,evidence_type,distance_meters,location_valid,face_count,face_valid,verification_source,captured_at) VALUES(1,1,'CHECK_IN',12,1,1,1,'DEMO',1)");
                db.execSQL("INSERT INTO location_logs(id,attendance_id,latitude,longitude,recorded_at,source) VALUES(1,1,0,0,1,'DEMO')");
                db.execSQL("INSERT INTO sensor_snapshots(id,attendance_evidence_id,sensor_type,availability_status,data_source,recorded_at) VALUES(1,1,'LIGHT','AVAILABLE','DEMO',1)");
            }
            if (throughVersionTwo) try (SQLiteOpenHelper helper=new SQLiteOpenHelper(context,name,null,2) {
                @Override public void onConfigure(SQLiteDatabase db) { db.setForeignKeyConstraintsEnabled(true); }
                @Override public void onCreate(SQLiteDatabase db) { fail("Unexpected fresh creation"); }
                @Override public void onUpgrade(SQLiteDatabase db,int from,int to) {
                    DatabaseHelper.get(context).onUpgrade(db,from,to);
                }
            }) {
                SQLiteDatabase db=helper.getWritableDatabase();
                assertEquals(2,db.getVersion());
                for (String table : new String[]{"users","locations","attendances","activities","location_logs","attendance_evidence","sensor_snapshots"}) {
                    try (Cursor c=db.rawQuery("SELECT COUNT(*) FROM "+table,null)) {
                        assertTrue(c.moveToFirst()); assertEquals(table.equals("locations")?2:1,c.getInt(0));
                    }
                }
                try (Cursor c=db.rawQuery("SELECT location_source,face_source,latitude FROM attendance_evidence",null)) {
                    assertTrue(c.moveToFirst()); assertEquals("DEMO",c.getString(0)); assertEquals("DEMO",c.getString(1)); assertTrue(c.isNull(2));
                }
                try (Cursor c=db.rawQuery("PRAGMA foreign_key_check",null)) { assertFalse(c.moveToFirst()); }
            }
            try (SQLiteOpenHelper helper=new SQLiteOpenHelper(context,name,null,5) {
                @Override public void onConfigure(SQLiteDatabase db) { db.setForeignKeyConstraintsEnabled(true); }
                @Override public void onCreate(SQLiteDatabase db) { fail("Unexpected fresh creation"); }
                @Override public void onUpgrade(SQLiteDatabase db,int from,int to) {
                    DatabaseHelper.get(context).onUpgrade(db,from,to);
                }
            }) {
                SQLiteDatabase db=helper.getWritableDatabase();
                assertEquals(5,db.getVersion());
                for (String table:new String[]{"users","locations","attendances","activities","location_logs",
                        "attendance_evidence","sensor_snapshots","sensor_history"}) {
                    try (Cursor c=db.rawQuery("SELECT COUNT(*) FROM "+table,null)) {
                        assertTrue(c.moveToFirst());
                        assertEquals(table.equals("locations")?2:table.equals("sensor_history")?0:1,c.getInt(0));
                    }
                }
                try (Cursor c=db.rawQuery("SELECT hex(password_hash) FROM users WHERE id=1",null)) {
                    assertTrue(c.moveToFirst()); assertEquals("0011",c.getString(0));
                }
                try (Cursor c=db.rawQuery("SELECT camera_source,face_source,photo_path_or_uri,capture_id FROM attendance_evidence",null)) {
                    assertTrue(c.moveToFirst());
                    assertEquals("DEMO",c.getString(0)); assertEquals("DEMO",c.getString(1));
                    assertTrue(c.isNull(2)); assertTrue(c.isNull(3));
                }
                try (Cursor c=db.rawQuery("SELECT photo_added_at FROM activities WHERE id=1",null)) {
                    assertTrue(c.moveToFirst());
                    assertTrue(c.isNull(0));
                }
                try (Cursor c=db.rawQuery("PRAGMA foreign_key_check",null)) { assertFalse(c.moveToFirst()); }
            }
        } finally { context.deleteDatabase(name); }
    }

    private static final class V1 extends SQLiteOpenHelper {
        V1(Context context,String name) { super(context,name,null,1); }
        @Override public void onUpgrade(SQLiteDatabase db,int from,int to) { fail("Unexpected v1 upgrade"); }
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
            sample(db, "Departemen Teknologi Informasi ITS", -7.2813, 112.7946);
            sample(db, "Perpustakaan ITS", -7.2806, 112.7952);
        }

        private static void sample(SQLiteDatabase db, String name, double lat, double lon) {
            long now = System.currentTimeMillis();
            db.execSQL("INSERT INTO locations(name,address,latitude,longitude,radius_meters,check_in_time,check_out_time,"
                    + "late_tolerance_minutes,is_active,is_sample,created_at,updated_at) VALUES(?,?,?,?,100,'07:30','17:00',10,1,1,?,?)",
                    new Object[]{name, "Sukolilo, Surabaya", lat, lon, now, now});
        }

    }
}
