package com.gatel.app.providers;

public final class DemoVerification {
    public record LocationResult(Double latitude, Double longitude, double distance, double accuracy,
                                 long timestamp, boolean available, boolean permission, String source) {
        public boolean passes(int radius) { return available && permission && accuracy <= 30 && distance <= radius; }
    }
    public record FaceResult(int faceCount, boolean valid, String photoUri, long timestamp, String source) { }
    public interface LocationProvider { LocationResult read(int radius, int scenario); }
    public interface FaceVerificationProvider { FaceResult read(int scenario); }

    public static final LocationProvider LOCATION = (radius, scenario) -> new LocationResult(null, null,
            scenario == 1 ? radius + 84.0 : radius * 0.42, scenario == 3 ? 90 : 8,
            System.currentTimeMillis(), scenario != 2 && scenario != 4, scenario != 5, "DEMO");
    public static final FaceVerificationProvider FACE = scenario -> new FaceResult(
            scenario == 0 ? 1 : scenario == 2 ? 2 : 0, scenario == 0, null, System.currentTimeMillis(), "DEMO");

    private DemoVerification() { }
}