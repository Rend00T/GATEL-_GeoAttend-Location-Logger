package com.gatel.app.services;

import java.util.Calendar;
import java.util.TimeZone;

public final class AttendancePolicy {
    private AttendancePolicy() { }

    public static int minute(String time) {
        if (time == null || !time.matches("(?:[01][0-9]|2[0-3]):[0-5][0-9]")) return -1;
        return Integer.parseInt(time.substring(0, 2)) * 60 + Integer.parseInt(time.substring(3));
    }

    public static String punctuality(long time, String arrival, String departure, int tolerance) {
        int start = minute(arrival), end = minute(departure);
        if (start < 0 || end < 0) return "UNKNOWN";
        Calendar clock = Calendar.getInstance(TimeZone.getTimeZone("Asia/Jakarta"));
        clock.setTimeInMillis(time);
        int seen = clock.get(Calendar.HOUR_OF_DAY) * 60 + clock.get(Calendar.MINUTE);
        if (end < start && seen <= end) seen += 1440;
        return seen > start + tolerance ? "LATE" : "ON_TIME";
    }

    public static long seconds(long start, long end) {
        return end > start ? (end - start) / 1000 : 0;
    }

    public static boolean fresh(long verified, long now) {
        return verified > 0 && now >= verified && now - verified <= 120_000;
    }
}