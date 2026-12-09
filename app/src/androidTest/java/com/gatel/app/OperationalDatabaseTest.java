package com.gatel.app;

import android.content.Context;
import android.database.Cursor;
import android.database.DatabaseUtils;
import android.database.sqlite.SQLiteDatabase;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import com.gatel.app.database.DatabaseHelper;
import com.gatel.app.models.AttendanceLocation;
import com.gatel.app.repositories.SQLiteOperations;
import com.gatel.app.services.AuthService;
import com.gatel.app.security.PasswordHasher;
import com.gatel.app.session.SessionManager;
import java.util.UUID;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public final class OperationalDatabaseTest {
    @Test public void accountsSessionsAndAttendanceAreIsolated() {
        Context context = ApplicationProvider.getApplicationContext();
        SessionManager session = new SessionManager(context);
        session.logout();
        AuthService auth = new AuthService(context,session);
        SQLiteOperations operations = new SQLiteOperations(context,auth);
        String workerA = "test-"+UUID.randomUUID();
        String workerB = "test-"+UUID.randomUUID();
        String password = "review fixture 01";
        auth.register(workerA,"Worker A","a@example.test",password);
        auth.register(workerB,"Worker B","b@example.test",password);
        expectRejection(() -> auth.register(workerA,"Another user","a@example.test",password));
        expectRejection(() -> auth.register("admin","New Admin","a@example.test",password));

        long a = auth.login(workerA,password,false).id;
        assertEquals(a,auth.restore().id);
        operations.profile("Updated A","a@example.test","");
        AttendanceLocation site = operations.snapshot().locations().get(0);
        expectRejection(() -> operations.saveLocation(site));
        expectRejection(() -> operations.confirm(verify(auth,site.id(),-1,1,0)));
        expectRejection(() -> operations.confirm(verify(auth,site.id(),-1,System.currentTimeMillis(),1)));
        long attendance = operations.confirm(verify(auth,site.id(),-1,System.currentTimeMillis(),0));
        expectRejection(() -> operations.confirm(verify(auth,site.id(),-1,System.currentTimeMillis(),0)));
        long photoAddedAt=System.currentTimeMillis();
        operations.saveActivity(-1,"Survey","Survei","Test activity","content://fixture/photo",photoAddedAt,null);
        long activity = operations.snapshot().activities().get(0).id();
        assertEquals(photoAddedAt,operations.snapshot().activities().get(0).photoAddedAt());
        operations.tracking("running",5);
        operations.tracking("paused",5);
        session.logout();
        assertNull(auth.restore());

        assertNotEquals(a,auth.login(workerB,password,false).id);
        assertEquals("Worker B",auth.restore().name);
        assertTrue(operations.snapshot().attendances().isEmpty());
        expectRejection(() -> operations.confirm(verify(auth,site.id(),attendance,System.currentTimeMillis(),0)));
        expectRejection(() -> operations.deleteActivity(activity));
        session.logout();
        auth.login(workerA,password,false);
        assertEquals("Updated A",auth.restore().name);
        assertEquals("paused",operations.snapshot().attendances().get(0).tracking());

        assertEquals(attendance,operations.confirm(verify(auth,site.id(),attendance,System.currentTimeMillis(),0)));
        expectRejection(() -> operations.confirm(verify(auth,site.id(),attendance,System.currentTimeMillis(),0)));
        expectRejection(() -> operations.deleteActivity(activity));
        SQLiteDatabase db = DatabaseHelper.get(context).getReadableDatabase();
        try (Cursor c = db.rawQuery("SELECT COUNT(*) FROM attendance_evidence WHERE attendance_id=?",
                new String[]{Long.toString(attendance)})) {
            assertTrue(c.moveToFirst());
            assertEquals(2,c.getInt(0));
        }
        try (Cursor c = db.rawQuery("SELECT password_hash,password_salt FROM users WHERE id=?",new String[]{Long.toString(a)})) {
            assertTrue(c.moveToFirst());
            assertEquals(32,c.getBlob(0).length);
            assertEquals(16,c.getBlob(1).length);
        }
        expectRejection(() -> operations.deleteAttendance(attendance));
        String adminIdentifier="test-admin-"+UUID.randomUUID();
        AuthService.insert(db,new PasswordHasher(),adminIdentifier,"Test Admin",
                adminIdentifier+"@example.test",password,"admin");
        long adminId=auth.login(adminIdentifier,password,false).id;
        try {
            operations.deleteAttendance(attendance);
            assertTrue(operations.snapshot().attendances().isEmpty());
            assertEquals(0,DatabaseUtils.longForQuery(db,"SELECT COUNT(*) FROM activities WHERE attendance_id=?",
                    new String[]{Long.toString(attendance)}));
            assertEquals(0,DatabaseUtils.longForQuery(db,"SELECT COUNT(*) FROM location_logs WHERE attendance_id=?",
                    new String[]{Long.toString(attendance)}));
            assertEquals(0,DatabaseUtils.longForQuery(db,"SELECT COUNT(*) FROM attendance_evidence WHERE attendance_id=?",
                    new String[]{Long.toString(attendance)}));
        } finally {
            session.logout();
            db.delete("users","id=?",new String[]{Long.toString(adminId)});
        }
    }

    private static void expectRejection(Runnable attempt) {
        try { attempt.run(); fail("Operation should have been rejected"); }
        catch (IllegalArgumentException expected) { }
    }
    private static com.gatel.app.models.VerificationAttempt verify(AuthService auth,long site,long session,long time,int scenario) {
        return new com.gatel.app.models.VerificationAttempt(auth.restore().id,site,session,
                java.util.UUID.randomUUID().toString(),time,null,scenario,com.gatel.app.providers.DemoVerification.FACE.read(0));
    }
}
