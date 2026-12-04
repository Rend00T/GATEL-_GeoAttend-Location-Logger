package com.gatel.app;

import android.content.Context;
import android.content.ContextWrapper;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.database.sqlite.SQLiteConstraintException;
import android.database.sqlite.SQLiteDatabase;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import com.gatel.app.database.DatabaseHelper;
import com.gatel.app.database.LegacyMigration;
import com.gatel.app.models.AttendanceLocation;
import com.gatel.app.repositories.SQLiteOperations;
import com.gatel.app.services.AuthService;
import com.gatel.app.session.SessionManager;
import java.util.UUID;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public final class MigrationAndTransactionTest {
    @Test public void legacyMigrationRetainsQuarantineAndRemovesPlaintext() {
        Context app = ApplicationProvider.getApplicationContext();
        String identifier = "test-"+UUID.randomUUID();
        SharedPreferences legacy = app.getSharedPreferences("legacy-fixture-"+identifier,Context.MODE_PRIVATE);
        Context isolatedLegacy = new ContextWrapper(app) {
            @Override public SharedPreferences getSharedPreferences(String name,int mode) {
                return name.equals("gatel_demo") ? legacy : super.getSharedPreferences(name,mode);
            }
        };
        legacy.edit().putString("registered_id",identifier).putString("registered_password","legacy fixture")
                .putString("name","Legacy Test").putString("email","legacy@example.test")
                .putString("history","{ malformed demo record").putString("role","admin").commit();
        SQLiteDatabase db = DatabaseHelper.get(app).getWritableDatabase();
        SessionManager session = new SessionManager(app);
        try {
            LegacyMigration.run(isolatedLegacy,db,session);
            LegacyMigration.run(isolatedLegacy,db,session);
            assertFalse(legacy.contains("registered_password"));
            assertFalse(legacy.contains("role"));
            assertEquals("{ malformed demo record",legacy.getString("history",""));
            assertEquals("worker",new AuthService(app,session).login(identifier,"legacy fixture",false).role);
            try (Cursor rows = db.rawQuery("SELECT COUNT(*) FROM users WHERE identifier=?",new String[]{identifier})) {
                assertTrue(rows.moveToFirst()); assertEquals(1,rows.getInt(0));
            }
        } finally {
            session.logout();
            app.deleteSharedPreferences("legacy-fixture-"+identifier);
        }
    }

    @Test public void failingEvidenceInsertRollsBackAttendance() {
        Context app = ApplicationProvider.getApplicationContext();
        String identifier = "test-"+UUID.randomUUID();
        SessionManager session = new SessionManager(app);
        AuthService auth = new AuthService(app,session);
        auth.register(identifier,"Rollback Worker","rollback@example.test","rollback fixture");
        long userId = auth.login(identifier,"rollback fixture",false).id;
        SQLiteOperations repository = new SQLiteOperations(app,auth);
        AttendanceLocation site = repository.snapshot().locations().get(0);
        SQLiteDatabase db = DatabaseHelper.get(app).getWritableDatabase();
        db.execSQL("CREATE TRIGGER fixture_evidence_rejected BEFORE INSERT ON attendance_evidence"
                +" WHEN (SELECT user_id FROM attendances WHERE id=NEW.attendance_id)="+userId
                +" BEGIN SELECT RAISE(ABORT,'test rollback'); END");
        try {
            try {
                repository.confirm(verify(auth,site.id(),-1,System.currentTimeMillis(),0));
                fail("Injected evidence failure must abort check-in");
            } catch (SQLiteConstraintException expected) {
                assertTrue(repository.snapshot().attendances().isEmpty());
            }
        } finally {
            db.execSQL("DROP TRIGGER fixture_evidence_rejected");
            session.logout();
        }
    }
    private static com.gatel.app.models.VerificationAttempt verify(AuthService auth,long site,long session,long time,int scenario) {
        return new com.gatel.app.models.VerificationAttempt(auth.restore().id,site,session,
                java.util.UUID.randomUUID().toString(),time,null,scenario,com.gatel.app.providers.DemoVerification.FACE.read(0));
    }
}
