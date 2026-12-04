package com.gatel.app.models;

public record SensorSnapshot(Type type, State state, Double x, Double y, Double z, Double scalar,
                             long recordedAt, long elapsedNanos, String source, int accuracy, long segment) {
    public enum State { AVAILABLE, WAITING, UNAVAILABLE, REGISTRATION_FAILED, PAUSED, STALE }
    public enum Type {
        ACCELEROMETER("m/s²",true), LIGHT("lux",false), PROXIMITY("cm",false), GYROSCOPE("rad/s",true);
        public final String unit;
        public final boolean vector;
        Type(String unit, boolean vector) { this.unit = unit; this.vector = vector; }
    }

    public static SensorSnapshot missing(Type type, State state, long at, String source) {
        return new SensorSnapshot(type,state,null,null,null,null,at,0,source,0,0);
    }

    public boolean usable() { return state == State.AVAILABLE && scalar != null; }
    public boolean wellFormed() {
        if (type == null || state == null || !("REAL".equals(source) || "DEMO".equals(source))
                || recordedAt <= 0) return false;
        if (state != State.AVAILABLE) return x == null && y == null && z == null && scalar == null;
        if (elapsedNanos <= 0 || !finite(scalar) || scalar < 0) return false;
        return type.vector ? finite(x) && finite(y) && finite(z) : x == null && y == null && z == null;
    }

    private static boolean finite(Double value) { return value != null && Double.isFinite(value); }
}