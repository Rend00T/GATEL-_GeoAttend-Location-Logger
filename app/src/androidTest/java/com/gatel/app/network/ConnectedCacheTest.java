package com.gatel.app.network;

import androidx.test.core.app.ApplicationProvider;
import com.gatel.app.models.SensorSnapshot;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public final class ConnectedCacheTest {
    @Test public void sensorHistoryIsScopedToAccountAndUsesHalfOpenTimeRange() {
        var context=ApplicationProvider.<android.content.Context>getApplicationContext();
        ConnectedCache cache=new ConnectedCache(context);
        long recordedAt=System.currentTimeMillis();
        SensorSnapshot sample=new SensorSnapshot(SensorSnapshot.Type.LIGHT,SensorSnapshot.State.AVAILABLE,
                null,null,null,8.0,recordedAt,1_000_000_000L,"REAL",3,1);
        try {
            cache.recordSensorHistory("https://server.example/api/v1/|1",sample);
            assertEquals(List.of(sample),cache.sensorHistory("https://server.example/api/v1/|1",
                    recordedAt,recordedAt+1));
            assertTrue(cache.sensorHistory("https://server.example/api/v1/|2",
                    recordedAt,recordedAt+1).isEmpty());
            assertTrue(cache.sensorHistory("https://server.example/api/v1/|1",
                    recordedAt-1,recordedAt).isEmpty());
        } finally {cache.close();}
    }
}
