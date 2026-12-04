package com.gatel.app.providers;

import com.gatel.app.models.Attendance;
import com.gatel.app.services.AttendancePolicy;

public interface TrackingProvider {
    record Metrics(long seconds, long points, double meters, String source) { }

    Metrics elapsedSegment(Attendance session, long wallTime, long processStart, long elapsedRealtime);

    TrackingProvider DEMO = (session, wallTime, processStart, elapsedRealtime) -> {
        if (!session.tracking().equals("running") || session.trackingStart() == 0)
            return new Metrics(0, 0, 0, "DEMO");
        long seconds = processStart >= 0 ? AttendancePolicy.seconds(processStart, elapsedRealtime)
                : Math.min(86_400, AttendancePolicy.seconds(session.trackingStart(), wallTime));
        long points = seconds / session.interval();
        return new Metrics(seconds, points, points * 7.0, "DEMO");
    };
}