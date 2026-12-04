package com.gatel.app.session;

import android.content.Context;
import android.content.SharedPreferences;

public final class SessionManager {
    private static volatile long processUser;
    private final SharedPreferences preferences;

    public SessionManager(Context context) {
        preferences = context.getSharedPreferences("gatel_settings", Context.MODE_PRIVATE);
    }

    public long userId() {
        return processUser != 0 ? processUser : preferences.getLong("authenticated_user", 0);
    }

    public void login(long id, String identifier, boolean remember) {
        preferences.edit().putLong("authenticated_user", remember ? id : 0)
                .putString("remember_id", remember ? identifier : "").apply();
        processUser = id;
    }

    public void logout() {
        processUser = 0;
        preferences.edit().remove("authenticated_user").apply();
    }

    public String read(String key, String fallback) { return preferences.getString(key, fallback); }
    public void write(String key, String value) { preferences.edit().putString(key, value).apply(); }
}