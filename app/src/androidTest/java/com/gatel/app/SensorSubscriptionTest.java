package com.gatel.app;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import com.gatel.app.models.SensorSnapshot;
import com.gatel.app.sensors.SensorController;
import java.util.EnumSet;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public final class SensorSubscriptionTest {
    @Test public void restartedSubscriptionRequiresANewReading() {
        SensorController controller=new SensorController(ApplicationProvider.getApplicationContext());
        var light=SensorSnapshot.Type.LIGHT;
        controller.mode(true,"Terang");
        long start=System.currentTimeMillis();
        try {
            controller.monitor(EnumSet.of(light));
            controller.tick();
            assertTrue(controller.capture(start).stream().anyMatch(value -> value.type()==light && value.usable()));
            controller.stop();
            assertNull(controller.latest(light));
            controller.monitor(EnumSet.of(light));
            assertEquals(SensorSnapshot.State.WAITING,controller.state(light));
            assertFalse(controller.capture(start).stream().anyMatch(SensorSnapshot::usable));
            controller.tick();
            assertEquals(SensorSnapshot.State.AVAILABLE,controller.state(light));
        } finally {
            controller.stop();
        }
    }
}
