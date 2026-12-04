package com.gatel.app.models;

public record AttendanceLocation(long id, String name, String address, double latitude, double longitude,
                                 int radius, String arrival, String departure, int tolerance, boolean active,
                                 boolean sample, boolean confirmed) {
    public AttendanceLocation(long id, String name, String address, double latitude, double longitude,
                              int radius, String arrival, String departure, int tolerance, boolean active) {
        this(id,name,address,latitude,longitude,radius,arrival,departure,tolerance,active,false,false);
    }
}