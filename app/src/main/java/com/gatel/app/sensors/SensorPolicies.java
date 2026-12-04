package com.gatel.app.sensors;

public final class SensorPolicies {
    private SensorPolicies() { }
    public static final double GRAVITY = 9.80665;
    public static final long SECOND = 1_000_000_000L;

    public static double magnitude(double x, double y, double z) {
        return Math.sqrt(x*x+y*y+z*z);
    }

    public static boolean quietAcceleration(com.gatel.app.models.SensorSnapshot old,
                                            com.gatel.app.models.SensorSnapshot sample) {
        if (old==null || sample==null || !old.wellFormed() || !sample.wellFormed()
                || !old.usable() || !sample.usable() || !old.type().vector || !sample.type().vector) return false;
        long elapsed=sample.elapsedNanos()-old.elapsedNanos();
        return elapsed>0 && elapsed<400_000_000L
                && magnitude(sample.x()-old.x(),sample.y()-old.y(),sample.z()-old.z())<0.8
                && Math.abs(sample.scalar()-GRAVITY)<1.2;
    }

    public static boolean lowRotation(double angularSpeed) {
        return Double.isFinite(angularSpeed) && angularSpeed>=0 && angularSpeed<0.35;
    }

    public static boolean near(double value, double range) {
        return Double.isFinite(value) && Double.isFinite(range) && value >= 0 && range > 0 && value < range;
    }

    public static String lighting(double lux) {
        return lux < 30 ? "Gelap" : lux > 300 ? "Terang" : "Normal";
    }

    public static final class Stability {
        private long quietSince = -1;
        private boolean stable;
        public void observe(boolean quiet,long time) {
            if (!quiet) { quietSince=-1; stable=false; }
            else {
                if (quietSince<0) quietSince=time;
                stable=time-quietSince>=SECOND;
            }
        }
        public boolean stable() { return stable; }
    }

    public static final class ShakeDetector {
        private long peak = -1, pastShake = -1;
        private int count;
        public boolean observe(double acceleration, long time) {
            if (acceleration < 2.15*GRAVITY || pastShake>=0 && time-pastShake<1_800_000_000L) return false;
            long prior=peak;
            peak=time;
            if (prior<0 || time-prior<15_000_000L || time-prior>350_000_000L) return false;
            peak=-1;
            pastShake=time;
            count++;
            return true;
        }
        public int count() { return count; }
    }

    public static final class LightThemePolicy {
        private Boolean dark;
        private Boolean candidate;
        private long since;
        public LightThemePolicy(Boolean initial) { dark=initial; }
        public Boolean observe(double lux,long time) {
            if (!Double.isFinite(lux) || lux<0) { dark=null; candidate=null; return null; }
            Boolean proposed=lux<30 ? Boolean.TRUE : lux>80 ? Boolean.FALSE : null;
            if (proposed==null || proposed.equals(dark)) { candidate=null; return dark; }
            if (!proposed.equals(candidate)) { candidate=proposed; since=time; }
            if (time-since>=2_500_000_000L) { dark=proposed; candidate=null; }
            return dark;
        }
    }
}