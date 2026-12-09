package com.gatel.app.repositories;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.DatabaseUtils;
import android.database.sqlite.SQLiteDatabase;
import android.os.SystemClock;
import com.gatel.app.database.DatabaseHelper;
import com.gatel.app.models.*;
import com.gatel.app.BuildConfig;
import com.gatel.app.ai.FaceEvidence;
import com.gatel.app.ai.FaceValidationPolicy;
import com.gatel.app.media.AttendancePhotoStore;
import java.io.File;
import java.io.IOException;
import com.gatel.app.location.GeofenceValidator;
import com.gatel.app.providers.DemoVerification;
import com.gatel.app.providers.TrackingProvider;
import com.gatel.app.services.AuthService;
import com.gatel.app.services.AttendancePolicy;
import java.util.ArrayList;
import java.util.List;

public final class SQLiteOperations implements OperationalRepository {
    private final DatabaseHelper helper;
    private final AuthService auth;
    private final AttendancePhotoStore photos;
    private static volatile long runningId;
    private static volatile long runningElapsed;

    public SQLiteOperations(Context context, AuthService auth) {
        this.helper = DatabaseHelper.get(context);
        this.auth = auth;
        this.photos = new AttendancePhotoStore(context);
    }

    private User require(String role) {
        User actor = auth.restore();
        if (actor == null || role != null && !role.equals(actor.role))
            throw new IllegalArgumentException("Akses tidak diizinkan");
        return actor;
    }

    @Override public Snapshot snapshot() {
        User user = auth.restore();
        if (user == null) return new Snapshot(null, java.util.Collections.emptyList(), java.util.Collections.emptyList(), java.util.Collections.emptyList(), 0);
        SQLiteDatabase db = helper.getReadableDatabase();
        boolean admin = user.role.equals("admin");
        ArrayList<AttendanceLocation> locations = new ArrayList<>();
        try (Cursor c = db.rawQuery("SELECT * FROM locations" + (admin ? "" : " WHERE is_active=1") + " ORDER BY name", null)) {
            while (c.moveToNext()) locations.add(location(c));
        }
        ArrayList<Attendance> attendances = new ArrayList<>();
        try (Cursor c = db.rawQuery("SELECT a.*,u.identifier,u.full_name FROM attendances a JOIN users u ON u.id=a.user_id WHERE "
                + (admin ? "u.role='worker'" : "a.user_id=?") + " ORDER BY a.check_in_at DESC,a.id DESC",
                admin ? null : args(user.id))) {
            while (c.moveToNext()) attendances.add(attendance(c));
        }
        ArrayList<FieldActivity> activities = new ArrayList<>();
        try (Cursor c = db.rawQuery("SELECT f.* FROM activities f JOIN users u ON u.id=f.user_id WHERE "
                + (admin ? "u.role='worker'" : "f.user_id=?") + " ORDER BY f.created_at DESC,f.id DESC",
                admin ? null : args(user.id))) {
            while (c.moveToNext()) activities.add(new FieldActivity(num(c,"id"),num(c,"attendance_id"),text(c,"title"),
                    text(c,"category"),text(c,"description"),text(c,"photo_uri"),text(c,"location_name_snapshot"),num(c,"created_at"),
                    num(c,"photo_added_at"),
                    c.isNull(c.getColumnIndexOrThrow("latitude")) ? null : decimal(c,"latitude"),
                    c.isNull(c.getColumnIndexOrThrow("longitude")) ? null : decimal(c,"longitude"),num(c,"location_measured_at")));
        }
        return new Snapshot(user, locations, attendances, activities, admin
                ? DatabaseUtils.longForQuery(db,"SELECT COUNT(*) FROM users WHERE role='worker'",null) : 0);
    }

    @Override public void profile(String name, String email, String photo) {
        User user = require(null);
        if (name.length() < 2 || name.length() > 100 || email.length() > 254
                || !android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches())
            throw new IllegalArgumentException("Periksa nama dan alamat email");
        ContentValues values = stamp();
        values.put("full_name", name);
        values.put("email", email);
        values.put("profile_image_uri", photo);
        helper.getWritableDatabase().update("users", values, "id=?", args(user.id));
    }

    @Override public void saveLocation(AttendanceLocation site) {
        User admin = require("admin");
        if (site.name().trim().isEmpty() || site.address().trim().isEmpty() || !Double.isFinite(site.latitude())
                || !Double.isFinite(site.longitude()) || Math.abs(site.latitude()) > 90 || Math.abs(site.longitude()) > 180
                || site.radius() < 20 || site.radius() > 500 || site.tolerance() < 0 || site.tolerance() > 180
                || AttendancePolicy.minute(site.arrival()) < 0 || AttendancePolicy.minute(site.departure()) < 0)
            throw new IllegalArgumentException("Periksa koordinat, radius, jadwal, dan toleransi");
        ContentValues values = stamp();
        values.put("name", site.name()); values.put("address", site.address());
        values.put("latitude", site.latitude()); values.put("longitude", site.longitude());
        values.put("radius_meters", site.radius()); values.put("check_in_time", site.arrival());
        values.put("check_out_time", site.departure()); values.put("late_tolerance_minutes", site.tolerance());
        values.put("is_active", site.active() ? 1 : 0);
        SQLiteDatabase db = helper.getWritableDatabase();
        if (site.confirmed()) {
            values.put("coordinate_confirmed_at", System.currentTimeMillis());
            values.put("coordinate_confirmed_by", admin.id);
        } else {
            values.putNull("coordinate_confirmed_at"); values.putNull("coordinate_confirmed_by");
        }
        if (site.id() > 0) ensureChanged(db.update("locations", values, "id=?", args(site.id())));
        else {
            values.put("created_by", admin.id); values.put("created_at", System.currentTimeMillis());
            db.insertOrThrow("locations", null, values);
        }
    }

    @Override public void saveActivity(long id, String title, String category, String description, String photo,
                                       long photoAddedAt, LocationFix fix) {
        User worker = require("worker");
        if (title.trim().isEmpty() || description.trim().isEmpty()) throw new IllegalArgumentException("Judul dan deskripsi wajib diisi");
        SQLiteDatabase db = helper.getWritableDatabase();
        db.beginTransaction();
        try {
            Attendance active = active(db, worker.id);
            if (active == null) throw new IllegalArgumentException("Mulai presensi sebelum menyimpan aktivitas");
            ContentValues values = stamp();
            values.put("title", title); values.put("category", category); values.put("description", description);
            values.put("photo_uri", photo);
            if (photo==null || photo.isEmpty() || photoAddedAt<=0) values.putNull("photo_added_at");
            else values.put("photo_added_at",photoAddedAt);
            if (id <= 0 && GeofenceValidator.quality(fix,SystemClock.elapsedRealtimeNanos()) == GeofenceValidator.Status.INSIDE) {
                values.put("latitude",fix.latitude()); values.put("longitude",fix.longitude());
                values.put("location_measured_at",fix.time()); values.put("location_source","REAL");
            }
            if (id > 0) ensureChanged(db.update("activities", values, "id=? AND user_id=? AND attendance_id=?",
                    args(id, worker.id, active.id())));
            else {
                values.put("user_id", worker.id); values.put("attendance_id", active.id());
                values.put("location_name_snapshot", active.location()); values.put("created_at", System.currentTimeMillis());
                db.insertOrThrow("activities", null, values);
            }
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }

    @Override public void deleteActivity(long id) {
        User worker = require("worker");
        SQLiteDatabase db = helper.getWritableDatabase();
        ensureChanged(db.delete("activities", "id=? AND user_id=? AND attendance_id IN"
                + " (SELECT id FROM attendances WHERE user_id=? AND attendance_status='IN_PROGRESS')", args(id,worker.id,worker.id)));
    }

    @Override public void deleteAttendance(long id) {
        require("admin");
        SQLiteDatabase db = helper.getWritableDatabase();
        ArrayList<String> photoIds = new ArrayList<>();
        db.beginTransaction();
        try {
            long workerId;
            try (Cursor row=db.rawQuery("SELECT a.user_id,a.attendance_status FROM attendances a"
                    + " JOIN users u ON u.id=a.user_id WHERE a.id=? AND u.role='worker'",args(id))) {
                if (!row.moveToFirst()) throw new IllegalArgumentException("Presensi tidak tersedia");
                workerId=row.getLong(0);
                if ("IN_PROGRESS".equals(row.getString(1)))
                    throw new IllegalArgumentException("Presensi yang sedang berlangsung tidak dapat dihapus");
            }
            try (Cursor row=db.rawQuery("SELECT photo_path_or_uri FROM attendance_evidence"
                    + " WHERE attendance_id=? AND photo_path_or_uri IS NOT NULL",args(id))) {
                while (row.moveToNext()) {
                    String photoId=row.getString(0);
                    if (AttendancePhotoStore.safeId(photoId)) photoIds.add(photoId);
                }
            }
            db.delete("sensor_snapshots","attendance_evidence_id IN"
                    + " (SELECT id FROM attendance_evidence WHERE attendance_id=?)",args(id));
            db.delete("attendance_evidence","attendance_id=?",args(id));
            db.delete("location_logs","attendance_id=?",args(id));
            db.delete("activities","attendance_id=? AND user_id=?",args(id,workerId));
            ensureChanged(db.delete("attendances","id=? AND user_id=? AND attendance_status<>'IN_PROGRESS'",
                    args(id,workerId)));
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
        for (String photoId:photoIds) {
            try {
                if (!photos.deleteCommitted(photoId))
                    android.util.Log.e("SQLiteOperations","Could not remove deleted attendance photo");
            } catch (IOException failure) {
                android.util.Log.e("SQLiteOperations","Could not remove deleted attendance photo",failure);
            }
        }
    }

    @Override public long confirm(VerificationAttempt attempt) {
        User worker = require("worker");
        long now = System.currentTimeMillis();
        FaceEvidence face=attempt.face();
        if (attempt.userId()!=worker.id || !AttendancePolicy.fresh(attempt.startedAt(),now)
                || !FaceValidationPolicy.eligible(face,worker.id,attempt.siteId(),attempt.attendanceId(),attempt.attemptId(),
                attempt.startedAt(),now,SystemClock.elapsedRealtimeNanos(),BuildConfig.DEBUG,attempt.real()))
            throw new IllegalArgumentException("Bukti kamera dan deteksi wajah tidak berlaku. Ambil ulang foto.");
        boolean checkout = attempt.attendanceId() > 0;
        SQLiteDatabase db = helper.getWritableDatabase();
        File published=null;
        boolean successful=false;
        long id;
        db.beginTransaction();
        try {
            Attendance open = active(db, worker.id);
            AttendanceLocation site;
            if (checkout) {
                if (open == null || open.id() != attempt.attendanceId() || open.locationId() != attempt.siteId()
                        || attempt.real() != open.source().equals("REAL"))
                    throw new IllegalArgumentException("Sesi presensi atau mode verifikasi tidak berlaku");
                site = new AttendanceLocation(open.locationId(),open.location(),"",open.latitude(),open.longitude(),
                        open.radius(),"","",0,true,false,true);
            } else {
                if (open != null) throw new IllegalArgumentException("Presensi masih aktif");
                try (Cursor c = db.rawQuery("SELECT * FROM locations WHERE id=? AND is_active=1", args(attempt.siteId()))) {
                    if (!c.moveToFirst()) throw new IllegalArgumentException("Lokasi tidak aktif");
                    site = location(c);
                }
            }
            LocationFix fix = attempt.gps();
            double distance, accuracy;
            String source = attempt.real() ? "REAL" : "DEMO";
            if (attempt.real()) {
                GeofenceValidator.Result verdict = GeofenceValidator.evaluate(fix, site.latitude(), site.longitude(),
                        site.radius(), site.confirmed(), SystemClock.elapsedRealtimeNanos());
                if (!verdict.accepted()) throw new IllegalArgumentException("GPS belum valid: " + verdict.status());
                distance = verdict.meters(); accuracy = fix.accuracy();
            } else {
                DemoVerification.LocationResult simulated = DemoVerification.LOCATION.read(site.radius(), attempt.demoScenario());
                if (!simulated.passes(site.radius())) throw new IllegalArgumentException("Simulasi GPS belum valid");
                distance = simulated.distance(); accuracy = simulated.accuracy();
            }
            if (checkout) {
                long end = Math.max(now, open.start());
                ContentValues update = trackingValues(open, "stopped", now, open.interval());
                update.put("attendance_status","COMPLETED"); update.put("check_out_at",end);
                update.put("duration_seconds", AttendancePolicy.seconds(open.start(),end));
                update.put("tracking_duration_seconds",update.getAsLong("tracking_accumulated_seconds"));
                ensureChanged(db.update("attendances",update,"id=? AND user_id=? AND attendance_status='IN_PROGRESS'",args(open.id(),worker.id)));
                id = open.id();
            } else {
                ContentValues entry = stamp();
                entry.put("user_id",worker.id); entry.put("location_id",site.id()); entry.put("location_name_snapshot",site.name());
                entry.put("latitude_snapshot",site.latitude()); entry.put("longitude_snapshot",site.longitude());
                entry.put("radius_snapshot",site.radius()); entry.put("schedule_snapshot",site.arrival()+"–"+site.departure());
                entry.put("check_in_at",now); entry.put("attendance_status","IN_PROGRESS");
                entry.put("punctuality_status",AttendancePolicy.punctuality(now,site.arrival(),site.departure(),site.tolerance()));
                entry.put("data_source",source); entry.put("tracking_source",source); entry.put("created_at",now);
                id = db.insertOrThrow("attendances",null,entry);
            }
            if ("REAL".equals(face.cameraSource)) {
                try {published=photos.publish(face.captureId,face.sha256);}
                catch (IOException failure) {throw new IllegalArgumentException("Bukti foto tidak tersedia. Ambil ulang foto.");}
            }
            ContentValues evidence = new ContentValues();
            evidence.put("attendance_id",id); evidence.put("evidence_type",checkout?"CHECK_OUT":"CHECK_IN");
            evidence.put("distance_meters",distance); evidence.put("location_accuracy_meters",accuracy);
            evidence.put("location_valid",1); evidence.put("face_count",face.count); evidence.put("face_valid",1);
            evidence.put("verification_source","REAL".equals(source) && "REAL".equals(face.faceSource)?"REAL":"DEMO");
            evidence.put("location_source",source); evidence.put("face_source",face.faceSource);
            evidence.put("camera_source",face.cameraSource);
            evidence.put("captured_at",now); evidence.put("face_measured_at",face.processedAt);
            evidence.put("face_processed_at",face.processedAt);
            if (published!=null) {
                evidence.put("capture_id",face.captureId); evidence.put("photo_path_or_uri",face.captureId);
                evidence.put("photo_requested_at",face.requestedAt); evidence.put("photo_captured_at",face.capturedAt);
                evidence.put("photo_sha256",face.sha256);
            }
            evidence.put("attempt_id",attempt.attemptId());
            if (fix != null) {
                evidence.put("latitude",fix.latitude()); evidence.put("longitude",fix.longitude());
                evidence.put("location_measured_at",fix.time()); evidence.put("mock_location",fix.mock()?1:0);
            }
            long evidenceId=db.insertOrThrow("attendance_evidence",null,evidence);
            saveSensorSnapshots(db,evidenceId,attempt,now);
            db.setTransactionSuccessful();
            successful=true;
        } finally {
            // If finalization throws, leave the file for reconciliation against committed rows.
            db.endTransaction();
            if (!successful && published!=null) published.delete();
        }
        if (checkout) runningId=0;
        return id;
    }

    private static void saveSensorSnapshots(SQLiteDatabase db,long evidenceId,VerificationAttempt attempt,long now) {
        java.util.EnumSet<SensorSnapshot.Type> seen=java.util.EnumSet.noneOf(SensorSnapshot.Type.class);
        String source=null;
        for (SensorSnapshot sample:attempt.sensors()) {
            if (sample==null || !sample.wellFormed() || !seen.add(sample.type())
                    || sample.recordedAt()<attempt.startedAt() || sample.recordedAt()>now
                    || sample.recordedAt()>attempt.face().capturedAt+1_000
                    || sample.usable() && sample.type().vector && sample.recordedAt()<attempt.face().requestedAt-2_000
                    || !BuildConfig.DEBUG && !"REAL".equals(sample.source())
                    || source!=null && !source.equals(sample.source()))
                throw new IllegalArgumentException("Bukti sensor tidak sesuai percobaan presensi.");
            source=sample.source();
            ContentValues values=new ContentValues();
            values.put("attendance_evidence_id",evidenceId);
            values.put("sensor_type",sample.type().name());
            values.put("availability_status",sample.state().name());
            values.put("data_source",sample.source());
            values.put("recorded_at",sample.recordedAt());
            values.put("unit",sample.type().unit);
            values.put("x",sample.x()); values.put("y",sample.y()); values.put("z",sample.z());
            values.put("scalar_value",sample.scalar());
            db.insertOrThrow("sensor_snapshots",null,values);
        }
    }

    @Override public List<HistoricalSensor> sensorSnapshots(long attendanceId) {
        User user=require(null);
        SQLiteDatabase db=helper.getReadableDatabase();
        ensureReadable(db,attendanceId,user);
        ArrayList<HistoricalSensor> result=new ArrayList<>();
        try (Cursor c=db.rawQuery("SELECT s.*,e.evidence_type FROM sensor_snapshots s JOIN attendance_evidence e"
                +" ON e.id=s.attendance_evidence_id WHERE e.attendance_id=? ORDER BY e.id,s.id",args(attendanceId))) {
            while(c.moveToNext()) {
                try {
                    SensorSnapshot sample=new SensorSnapshot(SensorSnapshot.Type.valueOf(text(c,"sensor_type")),
                            SensorSnapshot.State.valueOf(text(c,"availability_status")),nullable(c,"x"),nullable(c,"y"),
                            nullable(c,"z"),nullable(c,"scalar_value"),num(c,"recorded_at"),0,text(c,"data_source"),0,0);
                    result.add(new HistoricalSensor(text(c,"evidence_type"),sample));
                } catch (IllegalArgumentException incompatibleLegacy) {
                    // Legacy rows may have availability strings from an older fixture.
                }
            }
        }
        return result;
    }

    @Override public void recordSensorHistory(SensorSnapshot sample) {
        User user=require(null);
        if (sample==null || !sample.wellFormed() || !BuildConfig.DEBUG && !"REAL".equals(sample.source()))
            throw new IllegalArgumentException("Data sensor tidak valid.");
        ContentValues values=new ContentValues();
        values.put("user_id",user.id);
        values.put("sensor_type",sample.type().name());
        values.put("availability_status",sample.state().name());
        values.put("data_source",sample.source());
        values.put("recorded_at",sample.recordedAt());
        values.put("elapsed_nanos",sample.elapsedNanos());
        values.put("accuracy",sample.accuracy());
        values.put("segment",sample.segment());
        values.put("x",sample.x()); values.put("y",sample.y()); values.put("z",sample.z());
        values.put("scalar_value",sample.scalar());
        helper.getWritableDatabase().insertOrThrow("sensor_history",null,values);
    }

    @Override public List<SensorSnapshot> sensorHistory(long fromInclusive,long toExclusive) {
        User user=require(null);
        if (fromInclusive<0 || toExclusive<=fromInclusive)
            throw new IllegalArgumentException("Rentang riwayat sensor tidak valid.");
        ArrayList<SensorSnapshot> result=new ArrayList<>();
        try (Cursor c=helper.getReadableDatabase().rawQuery("SELECT * FROM sensor_history"
                +" WHERE user_id=? AND recorded_at>=? AND recorded_at<? ORDER BY recorded_at,id",
                new String[]{Long.toString(user.id),Long.toString(fromInclusive),Long.toString(toExclusive)})) {
            while(c.moveToNext()) {
                result.add(new SensorSnapshot(SensorSnapshot.Type.valueOf(text(c,"sensor_type")),
                        SensorSnapshot.State.valueOf(text(c,"availability_status")),nullable(c,"x"),nullable(c,"y"),
                        nullable(c,"z"),nullable(c,"scalar_value"),num(c,"recorded_at"),num(c,"elapsed_nanos"),
                        text(c,"data_source"),(int)num(c,"accuracy"),num(c,"segment")));
            }
        }
        return result;
    }

    private static Double nullable(Cursor c,String key) {
        int index=c.getColumnIndexOrThrow(key);
        return c.isNull(index)?null:c.getDouble(index);
    }

    @Override public void recoverTracking() {
        User user = auth.restore();
        if (user == null || !"worker".equals(user.role)) return;
        SQLiteDatabase db = helper.getWritableDatabase();
        Attendance open = active(db,user.id);
        if (open != null && open.tracking().equals("running") && runningId != open.id()) {
            db.execSQL("UPDATE attendances SET tracking_state='paused',tracking_started_at=NULL,tracking_started_elapsed=NULL,"
                    + "tracking_accumulated_seconds=MAX(tracking_accumulated_seconds,tracking_duration_seconds),updated_at=?"
                    + " WHERE id=? AND user_id=? AND tracking_state='running'",
                    new Object[]{System.currentTimeMillis(),open.id(),user.id});
        }
    }

    @Override public void appendRoute(long id, long segment, LocationFix fix) {
        User worker = require("worker");
        if (GeofenceValidator.quality(fix,SystemClock.elapsedRealtimeNanos()) != GeofenceValidator.Status.INSIDE) return;
        SQLiteDatabase db = helper.getWritableDatabase();
        db.beginTransaction();
        try {
            Attendance open = active(db,worker.id);
            if (open == null || open.id() != id || open.segment() != segment || !"REAL".equals(open.trackingSource())
                    || !"running".equals(open.tracking()) || fix.elapsedNanos() < open.trackingElapsed()) return;
            long routeSegment = segment * 1_000_000;
            double meters = 0;
            try (Cursor last = db.rawQuery("SELECT * FROM location_logs WHERE attendance_id=? AND source='REAL' ORDER BY id DESC LIMIT 1",args(id))) {
                if (last.moveToFirst() && num(last,"segment_id") / 1_000_000 == segment) {
                    long gap = fix.elapsedNanos() - num(last,"elapsed_nanos");
                    if (gap <= 0) return;
                    routeSegment = num(last,"segment_id");
                    if (gap > Math.max(45,open.interval()*3) * 1_000_000_000L) routeSegment++;
                    else {
                        meters = GeofenceValidator.distance(decimal(last,"latitude"),decimal(last,"longitude"),
                                fix.latitude(),fix.longitude());
                        if (meters < Math.max(4,Math.max(fix.accuracy(),decimal(last,"accuracy_meters")) * 0.5)
                                || meters / (gap / 1e9) > 55) return;
                    }
                }
            }
            ContentValues row = new ContentValues();
            row.put("attendance_id",id); row.put("latitude",fix.latitude()); row.put("longitude",fix.longitude());
            row.put("accuracy_meters",fix.accuracy()); row.put("recorded_at",fix.time());
            row.put("elapsed_nanos",fix.elapsedNanos()); row.put("segment_id",routeSegment); row.put("source","REAL");
            db.insertOrThrow("location_logs",null,row);
            ContentValues aggregate = stamp(); aggregate.put("tracking_point_count",open.points()+1);
            aggregate.put("tracking_distance_meters",open.distance()+meters);
            aggregate.put("tracking_duration_seconds",open.tracked()+liveSeconds(open,System.currentTimeMillis()));
            db.update("attendances",aggregate,"id=? AND user_id=?",args(id,worker.id));
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }

    private void ensureReadable(SQLiteDatabase db, long id, User actor) {
        try (Cursor row = db.rawQuery("SELECT id FROM attendances WHERE id=? AND (user_id=? OR ?='admin')",
                new String[]{Long.toString(id),Long.toString(actor.id),actor.role})) {
            if (!row.moveToFirst()) throw new IllegalArgumentException("Presensi tidak tersedia");
        }
    }

    @Override public List<LocationPoint> route(long attendanceId) {
        User actor = require(null);
        SQLiteDatabase db = helper.getReadableDatabase();
        ensureReadable(db,attendanceId,actor);
        ArrayList<LocationPoint> result = new ArrayList<>();
        try (Cursor c = db.rawQuery("SELECT * FROM location_logs WHERE attendance_id=? AND source='REAL' ORDER BY id",args(attendanceId))) {
            while (c.moveToNext()) result.add(new LocationPoint(decimal(c,"latitude"),decimal(c,"longitude"),
                    (float)decimal(c,"accuracy_meters"),num(c,"recorded_at"),num(c,"elapsed_nanos"),num(c,"segment_id")));
        }
        return result;
    }

    @Override public List<AttendanceEvidence> attendanceEvidence(long attendanceId) {
        User actor=require(null);
        SQLiteDatabase db=helper.getReadableDatabase();
        ensureReadable(db,attendanceId,actor);
        ArrayList<AttendanceEvidence> rows=new ArrayList<>();
        try (Cursor c=db.rawQuery("SELECT * FROM attendance_evidence WHERE attendance_id=? ORDER BY id",args(attendanceId))) {
            while (c.moveToNext()) {
                String id=text(c,"photo_path_or_uri");
                rows.add(new AttendanceEvidence(text(c,"evidence_type"),text(c,"location_source"),text(c,"camera_source"),
                        text(c,"face_source"),AttendancePhotoStore.safeId(id)?id:null,num(c,"photo_captured_at"),
                        (int)num(c,"face_count"),num(c,"face_valid")==1,nullable(c,"latitude"),nullable(c,"longitude"),
                        decimal(c,"distance_meters"),nullable(c,"location_accuracy_meters")));
            }
        }
        return rows;
    }

    @Override public List<String> evidence(long attendanceId) {
        ArrayList<String> rows=new ArrayList<>();
        for (AttendanceEvidence item:attendanceEvidence(attendanceId)) {
            rows.add(item.type()+" · GPS "+("REAL".equals(item.gpsSource())?"nyata":"simulasi")
                    +" · Selfie "+("REAL".equals(item.cameraSource())?"nyata":"simulasi"));
        }
        return rows;
    }

    @Override public void reconcilePhotos() {
        java.util.HashSet<String> references=new java.util.HashSet<>();
        SQLiteDatabase db=helper.getWritableDatabase();
        db.beginTransaction();
        try {
            try (Cursor row=db.rawQuery(
                    "SELECT photo_path_or_uri FROM attendance_evidence WHERE photo_path_or_uri IS NOT NULL",null)) {
                while (row.moveToNext()) references.add(row.getString(0));
            }
            photos.sweep(references,System.currentTimeMillis());
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    @Override public void tracking(String next, int interval) {
        User worker = require("worker");
        SQLiteDatabase db = helper.getWritableDatabase();
        db.beginTransaction();
        try {
            Attendance open = active(db,worker.id);
            if (open == null) throw new IllegalArgumentException("Mulai presensi sebelum merekam rute");
            long now = System.currentTimeMillis();
            if (!next.equals(open.tracking()) || interval != open.interval()) {
                ContentValues update = trackingValues(open,next,now,interval);
                ensureChanged(db.update("attendances",update,"id=? AND user_id=?",args(open.id(),worker.id)));
                runningId = next.equals("running") ? open.id() : 0;
                runningElapsed = SystemClock.elapsedRealtime();
            }
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }

    private static ContentValues trackingValues(Attendance open, String next, long now, int interval) {
        long elapsed = liveSeconds(open,now);
        long added = open.trackingSource().equals("REAL") ? 0 : elapsed / open.interval();
        ContentValues update = stamp();
        update.put("tracking_state",next); if (next.equals("running")) update.put("tracking_started_at",now);
        else update.putNull("tracking_started_at");
        if (next.equals("running")) {
            update.put("tracking_started_elapsed",SystemClock.elapsedRealtimeNanos());
            update.put("route_segment",open.segment()+1);
        } else update.putNull("tracking_started_elapsed");
        update.put("tracking_accumulated_seconds",open.tracked()+elapsed);
        update.put("tracking_duration_seconds",open.tracked()+elapsed);
        update.put("tracking_point_count",open.points()+added); update.put("tracking_distance_meters",open.distance()+added*7);
        update.put("tracking_interval_seconds",interval);
        return update;
    }

    public static long liveSeconds(Attendance selected, long now) {
        if (selected.trackingSource().equals("REAL")) return selected.tracking().equals("running") && runningId == selected.id()
                ? AttendancePolicy.seconds(runningElapsed, SystemClock.elapsedRealtime()) : 0;
        return TrackingProvider.DEMO.elapsedSegment(selected, now,
                runningId == selected.id() ? runningElapsed : -1, SystemClock.elapsedRealtime()).seconds();
    }

    private static Attendance active(SQLiteDatabase db, long id) {
        try (Cursor row = db.rawQuery("SELECT a.*,u.identifier,u.full_name FROM attendances a JOIN users u ON u.id=a.user_id"
                + " WHERE a.user_id=? AND a.attendance_status='IN_PROGRESS'",args(id))) {
            return row.moveToFirst() ? attendance(row) : null;
        }
    }

    private static Attendance attendance(Cursor c) {
        return new Attendance(num(c,"id"),num(c,"user_id"),num(c,"location_id"),text(c,"identifier"),text(c,"full_name"),
                text(c,"location_name_snapshot"),decimal(c,"latitude_snapshot"),decimal(c,"longitude_snapshot"),(int)num(c,"radius_snapshot"),
                text(c,"schedule_snapshot"),num(c,"check_in_at"),num(c,"check_out_at"),text(c,"attendance_status"),
                text(c,"punctuality_status"),num(c,"duration_seconds"),text(c,"tracking_state"),num(c,"tracking_started_at"),
                num(c,"tracking_accumulated_seconds"),(int)num(c,"tracking_interval_seconds"),num(c,"tracking_point_count"),
                decimal(c,"tracking_distance_meters"),text(c,"data_source"),text(c,"tracking_source"),num(c,"route_segment"),num(c,"tracking_started_elapsed"));
    }

    private static AttendanceLocation location(Cursor c) {
        return new AttendanceLocation(num(c,"id"),text(c,"name"),text(c,"address"),decimal(c,"latitude"),decimal(c,"longitude"),
                (int)num(c,"radius_meters"),text(c,"check_in_time"),text(c,"check_out_time"),(int)num(c,"late_tolerance_minutes"),num(c,"is_active")==1,num(c,"is_sample")==1,num(c,"coordinate_confirmed_at")>0);
    }
    private static ContentValues stamp() {
        ContentValues values = new ContentValues();
        values.put("updated_at",System.currentTimeMillis());
        return values;
    }
    private static void ensureChanged(int changed) {
        if (changed != 1) throw new IllegalArgumentException("Data tidak tersedia atau sudah dikunci");
    }
    private static String[] args(long... ids) {
        String[] result = new String[ids.length];
        for (int i=0; i<ids.length; i++) result[i]=Long.toString(ids[i]);
        return result;
    }
    private static long num(Cursor c,String key) { return c.getLong(c.getColumnIndexOrThrow(key)); }
    private static double decimal(Cursor c,String key) { return c.getDouble(c.getColumnIndexOrThrow(key)); }
    private static String text(Cursor c,String key) {
        String value = c.getString(c.getColumnIndexOrThrow(key));
        return value == null ? "" : value;
    }
}
