package com.gatel.app;

import com.gatel.app.models.SensorSnapshot;
import com.gatel.app.sensors.SensorPolicies;
import org.junit.Test;
import static org.junit.Assert.*;
import static com.gatel.app.models.SensorSnapshot.State.*;
import static com.gatel.app.models.SensorSnapshot.Type.*;

public final class SensorPoliciesTest {
    @Test public void stabilityNeedsSustainedQuietAndResetsOnMovement() {
        SensorPolicies.Stability policy=new SensorPolicies.Stability();
        assertFalse(policy.stable());
        assertEquals(SensorPolicies.GRAVITY,SensorPolicies.magnitude(0,0,SensorPolicies.GRAVITY),0.001);
        assertEquals(SensorPolicies.GRAVITY,SensorPolicies.magnitude(SensorPolicies.GRAVITY,0,0),0.001);
        policy.observe(true,1);
        policy.observe(true,500_000_000);
        assertFalse(policy.stable());
        policy.observe(true,1_000_000_001L);
        assertTrue(policy.stable());
        policy.observe(false,1_020_000_000L);
        assertFalse(policy.stable());
    }

    @Test public void shakeRequiresMultiplePeaksAndDebounces() {
        SensorPolicies.ShakeDetector detector=new SensorPolicies.ShakeDetector();
        assertFalse(detector.observe(9.81,100));
        assertFalse(detector.observe(25,100_000_000));
        assertTrue(detector.observe(25,150_000_000));
        assertFalse(detector.observe(26,200_000_000));
        assertFalse(detector.observe(25,2_000_000_000L));
        assertTrue(detector.observe(25,2_060_000_000L));
        assertEquals(2,detector.count());
    }

    @Test public void lightHysteresisKeepsCurrentModeBetweenThresholds() {
        SensorPolicies.LightThemePolicy policy=new SensorPolicies.LightThemePolicy(false);
        assertFalse(policy.observe(20,0));
        assertTrue(policy.observe(20,2_500_000_000L));
        assertTrue(policy.observe(50,3_000_000_000L));
        assertTrue(policy.observe(120,4_000_000_000L));
        assertFalse(policy.observe(120,6_500_000_000L));
        assertNull(policy.observe(Double.NaN,7_000_000_000L));
    }

    @Test public void proximityUsesEachDevicesReportedRange() {
        assertTrue(SensorPolicies.near(0,5));
        assertFalse(SensorPolicies.near(5,5));
        assertTrue(SensorPolicies.near(6,10));
        assertFalse(SensorPolicies.near(0,0));
        assertFalse(SensorPolicies.near(Double.NaN,5));
        assertEquals("Gelap",SensorPolicies.lighting(20));
    }

    @Test public void snapshotsRejectNonFiniteAndInventedMissingValues() {
        assertTrue(SensorSnapshot.missing(LIGHT,UNAVAILABLE,10,"REAL").wellFormed());
        assertFalse(new SensorSnapshot(LIGHT,UNAVAILABLE,null,null,null,0.0,10,0,"REAL",0,0).wellFormed());
        assertFalse(new SensorSnapshot(GYROSCOPE,AVAILABLE,Double.NaN,0.0,0.0,0.0,10,1,"REAL",0,0).wellFormed());
        assertTrue(new SensorSnapshot(ACCELEROMETER,AVAILABLE,0.0,0.0,9.81,9.81,10,1,"DEMO",0,0).wellFormed());
    }
    @Test public void historyCapsWindowRejectsDuplicateAndClearsForSourceChange() {
        com.gatel.app.sensors.SensorHistory history=new com.gatel.app.sensors.SensorHistory();
        assertTrue(history.snapshot().isEmpty());
        for (int i=1;i<=300;i++) history.add(light(i*200_000_000L,"REAL",1));
        assertTrue(history.snapshot().size()<=240);
        assertTrue(history.snapshot().get(0).elapsedNanos()>=15_000_000_000L);
        int count=history.snapshot().size();
        history.add(light(60_000_000_000L,"REAL",2));
        assertEquals(count,history.snapshot().size());
        history.clear();
        history.add(light(61_000_000_000L,"DEMO",2));
        assertEquals("DEMO",history.snapshot().get(0).source());
    }

    private static SensorSnapshot light(long time,String source,long segment) {
        return new SensorSnapshot(LIGHT,AVAILABLE,null,null,null,40.0,1,time,source,0,segment);
    }
}
