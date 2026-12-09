package com.gatel.app.models;

public record FieldActivity(long id, long attendanceId, String title, String category, String description,
                            String photo, String location, long created, long photoAddedAt,
                            Double latitude, Double longitude, long locationTime) { }