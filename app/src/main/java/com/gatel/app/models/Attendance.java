package com.gatel.app.models;

public record Attendance(long id, long userId, long locationId, String identifier, String worker,
                         String location, double latitude, double longitude, int radius, String schedule,
                         long start, long end, String status, String punctuality, long duration,
                         String tracking, long trackingStart, long tracked, int interval,
                         long points, double distance, String source, String trackingSource, long segment, long trackingElapsed) {
    public boolean active() { return "IN_PROGRESS".equals(status); }
}