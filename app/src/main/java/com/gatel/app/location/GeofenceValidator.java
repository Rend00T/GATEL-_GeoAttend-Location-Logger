package com.gatel.app.location;

import android.location.Location;
import com.gatel.app.models.LocationFix;

public final class GeofenceValidator {
    public enum Status { INSIDE, OUTSIDE, UNCERTAIN_BOUNDARY, LOW_ACCURACY, STALE, SITE_UNVERIFIED, MOCK_LOCATION, INVALID }
    public record Result(Status status, double meters) {
        public boolean accepted() { return status == Status.INSIDE; }
    }

    private GeofenceValidator() { }

    public static boolean coordinates(double lat, double lon) {
        return Double.isFinite(lat) && Double.isFinite(lon) && Math.abs(lat) <= 90 && Math.abs(lon) <= 180;
    }

    public static Status quality(LocationFix fix, long now) {
        if (fix == null || !coordinates(fix.latitude(), fix.longitude())) return Status.INVALID;
        if (fix.mock()) return Status.MOCK_LOCATION;
        if (!Float.isFinite(fix.accuracy()) || fix.accuracy() <= 0 || fix.accuracy() > 30) return Status.LOW_ACCURACY;
        if (fix.elapsedNanos() <= 0 || now < fix.elapsedNanos() || now - fix.elapsedNanos() > 30_000_000_000L) return Status.STALE;
        return Status.INSIDE;
    }

    public static Result evaluate(LocationFix fix, double lat, double lon, int radius, boolean confirmed, long now) {
        if (!confirmed) return new Result(Status.SITE_UNVERIFIED, Double.NaN);
        if (!coordinates(lat, lon) || radius < 20 || radius > 500) return new Result(Status.INVALID, Double.NaN);
        Status status = quality(fix, now);
        if (status != Status.INSIDE) return new Result(status, Double.NaN);
        double meters = distance(fix.latitude(), fix.longitude(), lat, lon);
        return new Result(boundary(meters, fix.accuracy(), radius), meters);
    }

    public static Status boundary(double meters, double accuracy, int radius) {
        if (meters + accuracy <= radius) return Status.INSIDE;
        if (meters - accuracy > radius) return Status.OUTSIDE;
        return Status.UNCERTAIN_BOUNDARY;
    }

    public static double distance(double lat, double lon, double targetLat, double targetLon) {
        float[] output = new float[1];
        Location.distanceBetween(lat, lon, targetLat, targetLon, output);
        return output[0];
    }
}