package com.gatel.app;

import android.database.sqlite.SQLiteDatabase;
import com.gatel.app.security.PasswordHasher;
import com.gatel.app.services.AuthService;

final class DemoAccounts {
    static void seed(SQLiteDatabase db) {
        for (String id : new String[]{"worker", "admin"}) {
            try (android.database.Cursor row = db.rawQuery("SELECT id FROM users WHERE identifier=?", new String[]{id})) {
                if (row.moveToFirst()) continue;
            }
            AuthService.insert(db, new PasswordHasher(), id, id.equals("admin") ? "Admin GATEL" : "Mahasiswa GATEL",
                    id + "@gatel.local", "demo123", id);
        }
    }
}