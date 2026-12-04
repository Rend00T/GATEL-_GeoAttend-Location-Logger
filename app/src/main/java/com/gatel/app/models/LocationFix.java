package com.gatel.app.models;

import android.location.Location;
import android.os.Build;

public record LocationFix(double latitude, double longitude, float accuracy, long time,
                          long elapsedNanos, boolean mock) {
    public static LocationFix from(Location value) {
        return new LocationFix(value.getLatitude(), value.getLongitude(),
                value.hasAccuracy() ? value.getAccuracy() : Float.NaN, value.getTime(),
                value.getElapsedRealtimeNanos(), isMock(value));
    }

    @SuppressWarnings("deprecation")
    private static boolean isMock(Location value) {
        return Build.VERSION.SDK_INT >= 31 ? value.isMock() : value.isFromMockProvider();
    }
}