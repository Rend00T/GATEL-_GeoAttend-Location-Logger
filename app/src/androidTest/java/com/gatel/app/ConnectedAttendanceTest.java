package com.gatel.app;

import android.content.Context;
import android.os.SystemClock;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.gatel.app.ai.FaceEvidence;
import com.gatel.app.media.AttendancePhotoStore;
import com.gatel.app.models.AttendanceLocation;
import com.gatel.app.models.LocationFix;
import com.gatel.app.models.VerificationAttempt;
import com.gatel.app.network.ConnectedOperations;
import java.util.Collections;
import java.util.UUID;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;
import static org.junit.Assume.assumeTrue;

@RunWith(AndroidJUnit4.class)
public final class ConnectedAttendanceTest {
    private static final String DEMO_PASSWORD="GatelSyntheticDemo2026";

    @Test public void adminAndWorkerSharePostgresAttendance() throws Exception {
        assumeTrue("Requires an explicitly designated synthetic backend",
                "true".equals(InstrumentationRegistry.getArguments().getString("gatelConnected")));
        Context app=ApplicationProvider.getApplicationContext();
        AttendancePhotoStore photos=new AttendancePhotoStore(app);
        ConnectedOperations repo=new ConnectedOperations(app,photos);
        String siteName="Connected fixture "+UUID.randomUUID();
        String worker="worker-"+UUID.randomUUID().toString().replace("-","");
        try {
            assertEquals("admin",repo.login("demo-admin",DEMO_PASSWORD,false).role);
            repo.saveLocation(new AttendanceLocation(-1,siteName,"Synthetic Android fixture",0,0,
                    100,"07:00","17:00",5,true,false,true));
            repo.logout();

            repo.register(worker,"Android fixture",worker+"@example.test",DEMO_PASSWORD);
            long workerId=repo.login(worker,DEMO_PASSWORD,false).id;
            AttendanceLocation site=repo.snapshot().locations().stream()
                    .filter(item->item.name().equals(siteName)).findFirst().orElseThrow();
            long attendance=submit(repo,photos,workerId,site.id(),-1);
            assertTrue(repo.snapshot().attendances().stream().anyMatch(record->record.id()==attendance && record.active()));
            repo.saveActivity(-1,"Synthetic activity","Survei","Connected test fixture","",null);
            repo.tracking("running",5);
            var tracking=repo.snapshot().attendances().stream().filter(row->row.id()==attendance).findFirst().orElseThrow();
            repo.appendRoute(attendance,tracking.segment(),
                    new LocationFix(0,0,5,System.currentTimeMillis(),SystemClock.elapsedRealtimeNanos(),false));
            assertEquals(1,repo.route(attendance).size());
            repo.tracking("paused",5);
            assertEquals(attendance,submit(repo,photos,workerId,site.id(),attendance));
            assertFalse(repo.snapshot().attendances().stream().filter(row->row.id()==attendance).findFirst().orElseThrow().active());
            repo.logout();

            assertEquals("admin",repo.login("demo-admin",DEMO_PASSWORD,false).role);
            var evidence=repo.attendanceEvidence(attendance);
            assertEquals(2,evidence.size());
            assertEquals("DEMO",evidence.get(0).gpsSource());
            assertEquals("REAL",evidence.get(0).faceSource());
            assertNotEquals(evidence.get(0).photoId(),evidence.get(1).photoId());
            var image=repo.thumbnail(evidence.get(0).photoId());
            assertNotNull(image);
            image.recycle();
            assertTrue(repo.csv("?workerId="+workerId).contains(siteName));
        } finally {repo.logout();}
    }

    private static long submit(ConnectedOperations repo,AttendancePhotoStore photos,long user,long site,long record) throws Exception {
        String attempt=UUID.randomUUID().toString();
        FaceEvidence face=PrivatePhotoEvidenceTest.fixture(photos,user,site,record,attempt,1);
        try {
            assertEquals(1,face.count);
            LocationFix location=new LocationFix(0,0,5,System.currentTimeMillis(),SystemClock.elapsedRealtimeNanos(),true);
            return repo.confirm(new VerificationAttempt(user,site,record,attempt,face.requestedAt,
                    location,0,face,Collections.emptyList()));
        } finally {photos.abandon(face.captureId);}
    }
}
