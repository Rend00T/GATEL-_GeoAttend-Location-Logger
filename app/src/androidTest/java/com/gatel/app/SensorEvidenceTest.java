package com.gatel.app;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteConstraintException;
import android.database.sqlite.SQLiteDatabase;
import android.os.SystemClock;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.gatel.app.database.DatabaseHelper;
import com.gatel.app.models.SensorSnapshot;
import com.gatel.app.models.SensorSnapshot.Type;
import com.gatel.app.models.SensorSnapshot.State;
import com.gatel.app.models.VerificationAttempt;
import com.gatel.app.providers.AndroidSensorProvider;
import com.gatel.app.providers.DemoVerification;
import com.gatel.app.repositories.OperationalRepository.HistoricalSensor;
import com.gatel.app.repositories.SQLiteOperations;
import com.gatel.app.services.AuthService;
import com.gatel.app.session.SessionManager;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public final class SensorEvidenceTest {
    @Test public void storesSeparateSnapshotsAndRollsBackFailedSnapshotWrite() {
        Context app=ApplicationProvider.getApplicationContext();
        SessionManager session=new SessionManager(app);
        AuthService auth=new AuthService(app,session);
        SQLiteOperations repository=new SQLiteOperations(app,auth);
        String user="test-"+UUID.randomUUID(), password="sensor fixture";
        auth.register(user,"Sensor Fixture","sensor@example.test",password);
        long id=auth.login(user,password,false).id;
        long site=repository.snapshot().locations().get(0).id();
        SQLiteDatabase db=DatabaseHelper.get(app).getWritableDatabase();
        db.execSQL("CREATE TRIGGER fail_fixture_sensor BEFORE INSERT ON sensor_snapshots WHEN "
                +"(SELECT a.user_id FROM attendance_evidence e JOIN attendances a ON a.id=e.attendance_id"
                +" WHERE e.id=NEW.attendance_evidence_id)="+id+" BEGIN SELECT RAISE(ABORT,'fixture'); END");
        try {
            try {
                repository.confirm(attempt(id,site,-1,"REAL",false));
                fail("Injected snapshot failure should roll back attendance");
            } catch (SQLiteConstraintException expected) {
                assertTrue(repository.snapshot().attendances().isEmpty());
            }
        } finally { db.execSQL("DROP TRIGGER fail_fixture_sensor"); }

        long attendance=repository.confirm(attempt(id,site,-1,"REAL",false));
        repository.confirm(attempt(id,site,attendance,"DEMO",true));
        List<HistoricalSensor> rows=repository.sensorSnapshots(attendance);
        assertEquals(2,rows.size());
        assertEquals("CHECK_IN",rows.get(0).evidenceType());
        assertEquals("REAL",rows.get(0).snapshot().source());
        assertNull(rows.get(0).snapshot().scalar());
        assertEquals(State.UNAVAILABLE,rows.get(0).snapshot().state());
        assertEquals("CHECK_OUT",rows.get(1).evidenceType());
        assertEquals("DEMO",rows.get(1).snapshot().source());
        assertEquals(28.0,rows.get(1).snapshot().scalar(),0.01);
        try (Cursor count=db.rawQuery("SELECT COUNT(DISTINCT s.attendance_evidence_id) FROM sensor_snapshots s"
                +" JOIN attendance_evidence e ON e.id=s.attendance_evidence_id WHERE e.attendance_id=?",
                new String[]{Long.toString(attendance)})) {
            assertTrue(count.moveToFirst()); assertEquals(2,count.getInt(0));
        }
        session.logout();
        String other="test-"+UUID.randomUUID();
        auth.register(other,"Other Fixture","other@example.test",password);
        auth.login(other,password,false);
        try {repository.sensorSnapshots(attendance); fail("Other worker read private sensor evidence");}
        catch (IllegalArgumentException expected) { assertTrue(repository.snapshot().attendances().isEmpty()); }
        finally { session.logout(); }
    }

    @Test public void persistsSensorChartHistoryPerAccount() {
        Context app=ApplicationProvider.getApplicationContext();
        SessionManager session=new SessionManager(app);
        AuthService auth=new AuthService(app,session);
        SQLiteOperations repository=new SQLiteOperations(app,auth);
        String password="sensor history fixture";
        String user="history-"+UUID.randomUUID();
        auth.register(user,"History Fixture","history@example.test",password);
        auth.login(user,password,false);
        try {
            long now=System.currentTimeMillis();
            SensorSnapshot sample=new SensorSnapshot(Type.ACCELEROMETER,State.AVAILABLE,1.0,2.0,3.0,
                    Math.sqrt(14),now,SystemClock.elapsedRealtimeNanos(),"REAL",3,7);

            repository.recordSensorHistory(sample);
            List<SensorSnapshot> persisted=new SQLiteOperations(app,auth).sensorHistory(now-1,now+1);
            assertEquals(1,persisted.size());
            assertEquals(sample,persisted.get(0));

            session.logout();
            String other="history-"+UUID.randomUUID();
            auth.register(other,"Other History Fixture","other-history@example.test",password);
            auth.login(other,password,false);
            assertTrue(repository.sensorHistory(now-1,now+1).isEmpty());
        } finally { session.logout(); }
    }

    @Test public void androidProviderRegistersAndStopsOnTheTestDevice() throws Exception {
        Context app=ApplicationProvider.getApplicationContext();
        AndroidSensorProvider provider=new AndroidSensorProvider(app);
        CountDownLatch reading=new CountDownLatch(1);
        var instrumentation=InstrumentationRegistry.getInstrumentation();
        instrumentation.runOnMainSync(() -> provider.monitor(EnumSet.of(Type.ACCELEROMETER),sample -> {
            if (sample.wellFormed() && sample.source().equals("REAL")) reading.countDown();
        }));
        try {
            if (provider.capability(Type.ACCELEROMETER).present() && provider.state(Type.ACCELEROMETER)!=State.REGISTRATION_FAILED)
                assertTrue("No accelerometer framework event",reading.await(6,TimeUnit.SECONDS));
            else assertTrue(provider.state(Type.ACCELEROMETER)==State.UNAVAILABLE
                    || provider.state(Type.ACCELEROMETER)==State.REGISTRATION_FAILED);
        } finally { instrumentation.runOnMainSync(provider::close); }
        if (provider.capability(Type.ACCELEROMETER).present()) assertEquals(State.PAUSED,provider.state(Type.ACCELEROMETER));
    }

    private static VerificationAttempt attempt(long user,long site,long attendance,String source,boolean available) {
        long now=System.currentTimeMillis();
        SensorSnapshot light=available?new SensorSnapshot(Type.LIGHT,State.AVAILABLE,null,null,null,28.0,
                now,SystemClock.elapsedRealtimeNanos(),source,0,0):
                SensorSnapshot.missing(Type.LIGHT,State.UNAVAILABLE,now,source);
        return new VerificationAttempt(user,site,attendance,UUID.randomUUID().toString(),now,null,0,
                DemoVerification.FACE.read(0),Collections.singletonList(light));
    }
}