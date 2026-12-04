package com.gatel.app.services;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteConstraintException;
import android.database.sqlite.SQLiteDatabase;
import android.os.SystemClock;
import android.util.Patterns;
import com.gatel.app.database.DatabaseHelper;
import com.gatel.app.models.User;
import com.gatel.app.security.PasswordHasher;
import com.gatel.app.session.SessionManager;
import java.util.Arrays;

public final class AuthService {
    private static long retryAfter;
    private final DatabaseHelper helper;
    private final SessionManager session;
    private final PasswordHasher hasher = new PasswordHasher();

    public AuthService(Context context, SessionManager session) {
        helper = DatabaseHelper.get(context);
        this.session = session;
    }

    public User restore() {
        long id = session.userId();
        if (id == 0) return null;
        try (Cursor row = helper.getReadableDatabase().query("users", null,
                "id=? AND is_active=1", new String[]{Long.toString(id)}, null, null, null)) {
            if (row.moveToFirst()) return readUser(row);
        }
        session.logout();
        return null;
    }

    public User login(String identifier, String password, boolean remember) {
        if (SystemClock.elapsedRealtime() < retryAfter) throw new IllegalArgumentException("Tunggu sebelum mencoba lagi");
        try (Cursor row = helper.getReadableDatabase().query("users", null,
                "identifier=? AND is_active=1", new String[]{identifier}, null, null, null)) {
            if (row.moveToFirst() && PasswordHasher.ALGORITHM.equals(text(row, "password_algorithm"))
                    && hasher.matches(password, row.getBlob(row.getColumnIndexOrThrow("password_salt")),
                    row.getInt(row.getColumnIndexOrThrow("password_iterations")),
                    row.getBlob(row.getColumnIndexOrThrow("password_hash")))) {
                User user = readUser(row);
                session.login(user.id, user.identifier, remember);
                retryAfter = 0;
                return user;
            }
        }
        retryAfter = SystemClock.elapsedRealtime() + 1000;
        throw new IllegalArgumentException("ID atau kata sandi tidak cocok, atau akun nonaktif");
    }

    public void register(String id, String name, String email, String password) {
        validateRegistration(id,name,email,password,8);
        try {
            insert(helper.getWritableDatabase(), hasher, id, name, email, password, "worker");
        } catch (SQLiteConstraintException duplicate) {
            throw new IllegalArgumentException("ID sudah digunakan");
        }
    }

    static void validateRegistration(String id,String name,String email,String password,int minimum) {
        if (!id.matches("[A-Za-z0-9._-]{3,64}") || id.equalsIgnoreCase("admin") || id.equalsIgnoreCase("worker"))
            throw new IllegalArgumentException("ID harus 3–64 karakter dan tersedia");
        if (name.length() < 2 || name.length() > 100 || email.length() > 254 || !Patterns.EMAIL_ADDRESS.matcher(email).matches())
            throw new IllegalArgumentException("Periksa nama dan alamat email");
        if (password.length() < minimum || password.length() > 256)
            throw new IllegalArgumentException("Gunakan " + minimum + "–256 karakter untuk kata sandi");
    }

    public static void insert(SQLiteDatabase db, PasswordHasher hasher, String id, String name,
                              String email, String password, String role) {
        byte[] salt = hasher.newSalt();
        byte[] hash = hasher.derive(password, salt, PasswordHasher.ITERATIONS);
        try {
            ContentValues record = new ContentValues();
            record.put("identifier", id);
            record.put("full_name", name);
            record.put("email", email);
            record.put("password_salt", salt);
            record.put("password_hash", hash);
            record.put("password_algorithm", PasswordHasher.ALGORITHM);
            record.put("password_iterations", PasswordHasher.ITERATIONS);
            record.put("role", role);
            long now = System.currentTimeMillis();
            record.put("created_at", now);
            record.put("updated_at", now);
            db.insertOrThrow("users", null, record);
        } finally {
            Arrays.fill(hash, (byte) 0);
        }
    }

    public static User readUser(Cursor row) {
        return new User(row.getLong(row.getColumnIndexOrThrow("id")), text(row, "identifier"),
                text(row, "full_name"), text(row, "email"), text(row, "role"), text(row, "profile_image_uri"));
    }

    private static String text(Cursor cursor, String column) {
        return cursor.getString(cursor.getColumnIndexOrThrow(column));
    }
}
