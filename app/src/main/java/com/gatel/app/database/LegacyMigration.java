package com.gatel.app.database;

import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.util.Patterns;
import com.gatel.app.security.PasswordHasher;
import com.gatel.app.services.AuthService;
import com.gatel.app.session.SessionManager;

public final class LegacyMigration {
    private LegacyMigration() { }

    public static void run(Context context, SQLiteDatabase db, SessionManager settings) {
        SharedPreferences legacy = context.getSharedPreferences("gatel_demo", Context.MODE_PRIVATE);
        if (legacy.getBoolean("phase2_migrated", false)) return;
        String id = legacy.getString("registered_id", "");
        String password = legacy.getString("registered_password", "");
        String name = legacy.getString("name", "");
        String email = legacy.getString("email", "");
        if (id.matches("[A-Za-z0-9._-]{3,64}") && !id.equalsIgnoreCase("worker") && !id.equalsIgnoreCase("admin")
                && password.length() >= 8 && password.length() <= 256 && name.length() >= 2
                && Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            db.beginTransaction();
            try (Cursor row = db.rawQuery("SELECT id FROM users WHERE identifier=?", new String[]{id})) {
                if (!row.moveToFirst()) AuthService.insert(db, new PasswordHasher(), id, name, email, password, "worker");
                db.setTransactionSuccessful();
            } finally { db.endTransaction(); }
        }
        for (String key : new String[]{"theme", "intro", "interval", "alerts", "remember_id", "light_scenario"}) {
            String value = legacy.getString(key, null);
            if (value != null && settings.read(key, null) == null) settings.write(key, value);
        }
        // Preserve ambiguous content in the original private file as a read-only quarantine.
        // No operational query or account reads those rows.
        if (!legacy.edit().remove("registered_password").remove("role").putBoolean("phase2_migrated", true).commit()) {
            throw new IllegalStateException("Could not finalize legacy credential migration");
        }
    }
}