package com.gatel.app.repositories;

import com.gatel.app.models.*;
import java.util.List;

public interface OperationalRepository {
    record Snapshot(User user, List<AttendanceLocation> locations, List<Attendance> attendances,
                    List<FieldActivity> activities, long workerCount) { }

    Snapshot snapshot();
    void profile(String name, String email, String photo);
    void saveLocation(AttendanceLocation location);
    void saveActivity(long id, String title, String category, String description, String photo,
                      long photoAddedAt, LocationFix fix);
    default void saveActivity(long id, String title, String category, String description, String photo, LocationFix fix) {
        saveActivity(id,title,category,description,photo,0,fix);
    }
    default void saveActivity(long id, String title, String category, String description, String photo) {
        saveActivity(id,title,category,description,photo,0,null);
    }
    void deleteActivity(long id);
    void deleteAttendance(long id);
    long confirm(VerificationAttempt verification);
    void appendRoute(long id, long segment, LocationFix fix);
    List<LocationPoint> route(long attendanceId);
    List<String> evidence(long attendanceId);
    List<AttendanceEvidence> attendanceEvidence(long attendanceId);
    void reconcilePhotos();
    record HistoricalSensor(String evidenceType, SensorSnapshot snapshot) { }
    List<HistoricalSensor> sensorSnapshots(long attendanceId);
    void recordSensorHistory(SensorSnapshot sample);
    List<SensorSnapshot> sensorHistory(long fromInclusive, long toExclusive);
    void recoverTracking();
    void tracking(String next, int interval);
}