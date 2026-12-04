package com.gatel.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.os.SystemClock;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.gatel.app.ai.FaceEvidence;
import com.gatel.app.ai.MlKitFaceVerifier;
import com.gatel.app.database.DatabaseHelper;
import com.gatel.app.media.AttendancePhotoStore;
import com.gatel.app.models.AttendanceEvidence;
import com.gatel.app.models.VerificationAttempt;
import com.gatel.app.repositories.SQLiteOperations;
import com.gatel.app.services.AuthService;
import com.gatel.app.session.SessionManager;
import java.io.File;
import java.io.FileOutputStream;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public final class PrivatePhotoEvidenceTest {
    @Test public void bundledModelCountsZeroOneAndTwoOnEvidenceImages() throws Exception {
        AttendancePhotoStore photos=new AttendancePhotoStore(ApplicationProvider.getApplicationContext());
        for (int people=0;people<=2;people++) {
            FaceEvidence evidence=fixture(photos,1,2,-1,UUID.randomUUID().toString(),people);
            try {assertEquals(people,evidence.count);}
            finally {photos.abandon(evidence.captureId);}
        }
    }

    @Test public void savesIndependentPhotosAndRejectsUnauthorizedHistoryAndModifiedImage() throws Exception {
        Context app=ApplicationProvider.getApplicationContext();
        AttendancePhotoStore photos=new AttendancePhotoStore(app);
        SessionManager session=new SessionManager(app);
        AuthService auth=new AuthService(app,session);
        SQLiteOperations repo=new SQLiteOperations(app,auth);
        String name="test-"+UUID.randomUUID(), password="photo fixture";
        auth.register(name,"Photo Fixture","photo@example.test",password);
        long user=auth.login(name,password,false).id;
        long site=repo.snapshot().locations().get(0).id();
        FaceEvidence altered=fixture(photos,user,site,-1,UUID.randomUUID().toString(),1);
        try (FileOutputStream out=new FileOutputStream(photos.staged(altered.captureId),true)) { out.write(1); }
        try { repo.confirm(attempt(altered)); fail("Changed photo was accepted"); }
        catch (IllegalArgumentException expected) { assertTrue(repo.snapshot().attendances().isEmpty()); }
        finally {photos.abandon(altered.captureId);}

        FaceEvidence rollback=fixture(photos,user,site,-1,UUID.randomUUID().toString(),1);
        var database=DatabaseHelper.get(app).getWritableDatabase();
        database.execSQL("CREATE TRIGGER fail_fixture_photo BEFORE INSERT ON attendance_evidence WHEN "
                +"(SELECT user_id FROM attendances WHERE id=NEW.attendance_id)="+user+" BEGIN SELECT RAISE(ABORT,'fixture'); END");
        try {
            try {repo.confirm(attempt(rollback));fail("Injected evidence failure must roll back");}
            catch (android.database.sqlite.SQLiteConstraintException expected) {
                assertTrue(repo.snapshot().attendances().isEmpty());
                assertNull(photos.thumbnail(rollback.captureId));
            }
        } finally {database.execSQL("DROP TRIGGER fail_fixture_photo");}

        FaceEvidence first=fixture(photos,user,site,-1,UUID.randomUUID().toString(),1);
        long attendance=repo.confirm(attempt(first));
        FaceEvidence second=fixture(photos,user,site,attendance,UUID.randomUUID().toString(),1);
        assertEquals(attendance,repo.confirm(attempt(second)));
        List<AttendanceEvidence> historical=repo.attendanceEvidence(attendance);
        assertEquals(2,historical.size());
        assertEquals("REAL",historical.get(0).cameraSource());
        assertEquals("REAL",historical.get(1).faceSource());
        assertEquals("DEMO",historical.get(0).gpsSource());
        assertNotEquals(historical.get(0).photoId(),historical.get(1).photoId());
        assertNotNull(photos.thumbnail(historical.get(0).photoId()));
        assertNotNull(photos.thumbnail(historical.get(1).photoId()));
        FaceEvidence abandoned=fixture(photos,user,site,-1,UUID.randomUUID().toString(),1);
        File orphan=photos.publish(abandoned.captureId,abandoned.sha256);
        long old=System.currentTimeMillis()-2*86_400_000L;
        assertTrue(orphan.setLastModified(old));
        File retained=new File(app.getFilesDir(),"attendance_evidence/committed/"+first.captureId+".jpg");
        assertTrue(retained.setLastModified(old));
        repo.reconcilePhotos();
        assertFalse(orphan.exists());
        assertNotNull(photos.thumbnail(first.captureId));
        session.logout();
        String other="test-"+UUID.randomUUID();
        auth.register(other,"Other Fixture","other@example.test",password);
        auth.login(other,password,false);
        try {repo.attendanceEvidence(attendance);fail("Unauthorized photo metadata");}
        catch (IllegalArgumentException expected) { }
        session.logout();
        DemoAccounts.seed(database);
        auth.login("admin","demo123",false);
        assertEquals(2,repo.attendanceEvidence(attendance).size());
        session.logout();
    }

    private static VerificationAttempt attempt(FaceEvidence face) {
        return new VerificationAttempt(face.userId,face.siteId,face.attendanceId,face.attemptId,
                face.requestedAt,null,0,face,java.util.Collections.emptyList());
    }

    private static FaceEvidence fixture(AttendancePhotoStore photos,long user,long site,long attendance,
                                        String attempt,int people) throws Exception {
        String id=AttendancePhotoStore.id();
        File raw=photos.raw(id);
        Bitmap image=Bitmap.createBitmap(people==2?600:300,300,Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(image);
        canvas.drawColor(0xffbbbbbb);
        if (people>0) {
            Context test=InstrumentationRegistry.getInstrumentation().getContext();
            try (var stream=test.getAssets().open("nasa-astronaut.png")) {
                Bitmap source=BitmapFactory.decodeStream(stream);
                for (int i=0;i<people;i++) canvas.drawBitmap(source,new Rect(150,45,305,200),
                        new Rect(i*300,0,(i+1)*300,300),null);
                source.recycle();
            }
        }
        try (FileOutputStream out=new FileOutputStream(raw)) { image.compress(Bitmap.CompressFormat.JPEG,90,out); }
        image.recycle();
        File evidence=photos.normalize(id,raw);
        long now=System.currentTimeMillis();
        CountDownLatch ready=new CountDownLatch(1);
        AtomicReference<FaceEvidence> result=new AtomicReference<>();
        try (MlKitFaceVerifier verifier=new MlKitFaceVerifier()) {
            verifier.verify(evidence,new MlKitFaceVerifier.Capture(user,site,attendance,attempt,id,now,now,
                    SystemClock.elapsedRealtimeNanos()),value -> {result.set(value);ready.countDown();},ready::countDown);
            assertTrue("ML Kit timed out",ready.await(25,TimeUnit.SECONDS));
            assertNotNull("ML Kit rejected the fixture file",result.get());
            return result.get();
        }
    }
}
