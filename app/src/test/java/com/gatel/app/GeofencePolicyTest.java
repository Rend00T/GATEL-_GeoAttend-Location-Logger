package com.gatel.app;

import com.gatel.app.location.GeofenceValidator;
import com.gatel.app.models.LocationFix;
import org.junit.Test;
import static com.gatel.app.location.GeofenceValidator.Status.*;
import static org.junit.Assert.*;

public final class GeofencePolicyTest {
    @Test public void configuredRadiusIsTheExactGeofenceBoundary() {
        assertEquals(INSIDE,GeofenceValidator.boundary(80,100));
        assertEquals(INSIDE,GeofenceValidator.boundary(100,100));
        assertEquals(OUTSIDE,GeofenceValidator.boundary(101,100));
    }

    @Test public void reportedAccuracyDoesNotShrinkTheRadiusButInvalidFixesAreRejected() {
        long now=40_000_000_000L;
        assertEquals(MOCK_LOCATION,GeofenceValidator.quality(new LocationFix(0,0,5,0,now,true),now));
        assertEquals(INSIDE,GeofenceValidator.quality(new LocationFix(0,0,100,0,now,false),now));
        assertEquals(INVALID,GeofenceValidator.quality(new LocationFix(0,0,Float.NaN,0,now,false),now));
        assertEquals(STALE,GeofenceValidator.quality(new LocationFix(0,0,5,0,1,false),now));
        assertEquals(INVALID,GeofenceValidator.quality(new LocationFix(Double.NaN,0,5,0,now,false),now));
        assertEquals(INSIDE,GeofenceValidator.quality(new LocationFix(0,0,5,0,now,false),now));
    }
}