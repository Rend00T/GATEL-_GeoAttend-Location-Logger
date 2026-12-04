package com.gatel.app;

import android.content.Context;
import android.os.SystemClock;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import com.gatel.app.database.DatabaseHelper;
import com.gatel.app.models.*;
import com.gatel.app.providers.DemoVerification;
import com.gatel.app.repositories.SQLiteOperations;
import com.gatel.app.services.AuthService;
import com.gatel.app.session.SessionManager;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public final class RealRouteTest {
    @Test public void persistsMeasuredRouteSeparatesSegmentsAndUsesHybridProvenance() {
        Context app=ApplicationProvider.getApplicationContext();
        SessionManager session=new SessionManager(app);
        AuthService auth=new AuthService(app,session);
        SQLiteOperations repository=new SQLiteOperations(app,auth);
        DemoAccounts.seed(DatabaseHelper.get(app).getWritableDatabase());
        auth.login("admin","demo123",false);
        String siteName="Test coordinate "+java.util.UUID.randomUUID();
        repository.saveLocation(new AttendanceLocation(-1,siteName,"Fixture",0,0,120,"07:30","17:00",10,true,false,true));
        AttendanceLocation site=null;
        for (AttendanceLocation item:repository.snapshot().locations()) if (item.name().equals(siteName)) site=item;
        assertNotNull(site);
        session.logout();
        String worker="test-"+java.util.UUID.randomUUID();
        auth.register(worker,"GPS Fixture","gps@example.test","fixture password");
        User actor=auth.login(worker,"fixture password",false);
        long id=repository.confirm(attempt(actor.id,site.id(),-1,fix(0,0)));
        repository.tracking("running",5);
        Attendance open=repository.snapshot().attendances().get(0);
        LocationFix first=fix(0,0);
        repository.appendRoute(id,open.segment(),first);
        repository.appendRoute(id,open.segment(),first);
        SystemClock.sleep(450);
        repository.appendRoute(id,open.segment(),fix(0,0.00010));
        repository.tracking("paused",5);
        repository.appendRoute(id,open.segment(),fix(0,0.0002));
        repository.tracking("running",10);
        Attendance resumed=repository.snapshot().attendances().get(0);
        repository.appendRoute(id,resumed.segment(),fix(0,0.0005));
        assertEquals(3,repository.route(id).size());
        assertNotEquals(repository.route(id).get(1).segment(),repository.route(id).get(2).segment());
        Attendance before=repository.snapshot().attendances().get(0);
        assertTrue(before.distance()>10 && before.distance()<13);
        repository.confirm(attempt(actor.id,site.id(),id,fix(0,0)));
        assertEquals(2,repository.evidence(id).size());
        assertTrue(repository.evidence(id).get(0).contains("GPS nyata · Selfie simulasi"));
        session.logout();
    }

    private static LocationFix fix(double latitude,double longitude) {
        return new LocationFix(latitude,longitude,4,System.currentTimeMillis(),SystemClock.elapsedRealtimeNanos(),false);
    }

    private static VerificationAttempt attempt(long actor,long site,long attendance,LocationFix fix) {
        return new VerificationAttempt(actor,site,attendance,java.util.UUID.randomUUID().toString(),
                System.currentTimeMillis(),fix,-1,DemoVerification.FACE.read(0));
    }
}