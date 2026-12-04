package com.gatel.app.services;

import android.database.DatabaseUtils;
import android.database.sqlite.SQLiteDatabase;
import com.gatel.app.security.PasswordHasher;

/** The device custodian provisions the first account before handing over a fresh installation. */
public final class InitialAdminSetup {
    private static final int OPEN = 0x47415445;

    private InitialAdminSetup() { }

    public static void initializeFreshDatabase(SQLiteDatabase db) {
        db.execSQL("PRAGMA application_id = " + OPEN);
    }

    public static boolean available(SQLiteDatabase db) {
        return DatabaseUtils.longForQuery(db,"PRAGMA application_id",null)==OPEN
                && DatabaseUtils.longForQuery(db,"SELECT EXISTS(SELECT 1 FROM users)",null)==0;
    }

    public static void provision(SQLiteDatabase db,String id,String name,String email,
                                 String password,String confirmation) {
        AuthService.validateRegistration(id,name,email,password,12);
        if (!password.equals(confirmation)) throw new IllegalArgumentException("Kata sandi berbeda");
        if (password.codePoints().noneMatch(Character::isLetter)
                || password.codePoints().noneMatch(Character::isDigit))
            throw new IllegalArgumentException("Gunakan huruf dan angka untuk kata sandi pengelola");
        db.beginTransaction();
        try {
            if (!available(db)) throw new IllegalArgumentException("Penyiapan pengelola sudah ditutup");
            AuthService.insert(db,new PasswordHasher(),id,name,email,password,"admin");
            db.execSQL("PRAGMA application_id = 0");
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }
}
