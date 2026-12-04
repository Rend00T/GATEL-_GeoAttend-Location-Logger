package com.gatel.app;

import android.database.DatabaseUtils;
import android.database.sqlite.SQLiteDatabase;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import com.gatel.app.database.DatabaseHelper;
import com.gatel.app.security.PasswordHasher;
import com.gatel.app.services.InitialAdminSetup;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public final class InitialAdminSetupTest {
    private static final String FIXTURE = "LocalTestPass2026";

    @Test public void onlyOneConcurrentSetupCanSucceed() throws Exception {
        try (SQLiteDatabase db=freshDatabase()) {
            assertTrue(InitialAdminSetup.available(db));
            assertThrows(IllegalArgumentException.class,() ->
                    InitialAdminSetup.provision(db,"manager","Test Manager","manager@example.test",FIXTURE,"wrong"));
            assertTrue(InitialAdminSetup.available(db));
            var threads=Executors.newFixedThreadPool(2);
            try {
                var first=threads.submit(() -> provision(db,"manager-one"));
                var second=threads.submit(() -> provision(db,"manager-two"));
                assertNotEquals(first.get(15,TimeUnit.SECONDS),second.get(15,TimeUnit.SECONDS));
            } finally {
                threads.shutdownNow();
            }
            assertEquals(1,DatabaseUtils.longForQuery(db,"SELECT count(*) FROM users WHERE role='admin'",null));
            try (var row=db.rawQuery("SELECT password_hash,password_salt,password_iterations FROM users",null)) {
                assertTrue(row.moveToFirst());
                assertTrue(new PasswordHasher().matches(FIXTURE,row.getBlob(1),row.getInt(2),row.getBlob(0)));
            }
            db.delete("users",null,null);
            assertFalse(InitialAdminSetup.available(db));
            assertFalse(provision(db,"new-manager"));
            try (var check=db.rawQuery("PRAGMA integrity_check",null)) {
                assertTrue(check.moveToFirst());
                assertEquals("ok",check.getString(0));
            }
            try (var check=db.rawQuery("PRAGMA foreign_key_check",null)) {
                assertFalse(check.moveToFirst());
            }
        }
    }

    @Test public void existingDatabaseDoesNotOpenSetupBasedOnUserCount() {
        try (SQLiteDatabase db=freshDatabase()) {
            db.execSQL("PRAGMA application_id = 0");
            assertFalse(InitialAdminSetup.available(db));
            assertFalse(provision(db,"new-manager"));
        }
    }

    private static SQLiteDatabase freshDatabase() {
        SQLiteDatabase db=SQLiteDatabase.create(null);
        DatabaseHelper helper=DatabaseHelper.get(ApplicationProvider.getApplicationContext());
        helper.onConfigure(db);
        helper.onCreate(db);
        return db;
    }

    private static boolean provision(SQLiteDatabase db,String id) {
        try {
            InitialAdminSetup.provision(db,id,"Test Manager","manager@example.test",FIXTURE,FIXTURE);
            return true;
        } catch (IllegalArgumentException alreadyProvisioned) {
            return false;
        }
    }
}
