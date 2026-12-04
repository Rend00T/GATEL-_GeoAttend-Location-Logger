package com.gatel.app;

final class DemoRules {
    private DemoRules() { }

    static boolean locationPassed(int locationScenario) { return locationScenario == 0; }
    static boolean selfiePassed(int selfieScenario) { return selfieScenario == 0; }

    static boolean canConfirm(int locationScenario, int selfieScenario, boolean checkingOut,
                              boolean hasActiveSession) {
        return locationPassed(locationScenario) && selfiePassed(selfieScenario)
                && checkingOut == hasActiveSession;
    }

    static long recordedPoints(long trackingSeconds, String interval) {
        int secondsPerPoint = interval.equals("30 detik") ? 30
                : interval.equals("10 detik") ? 10 : 5;
        return Math.max(0, trackingSeconds) / secondsPerPoint;
    }

    static String csvField(String value) {
        String safe = value.trim();
        if (!safe.isEmpty() && "=+-@".indexOf(safe.charAt(0)) >= 0) value = "'" + value;
        return "\"" + value.replace("\"", "\"\"") + "\"";
    }
}