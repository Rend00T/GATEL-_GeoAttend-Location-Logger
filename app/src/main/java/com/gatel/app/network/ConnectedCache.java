package com.gatel.app.network;

import android.content.ContentValues;
import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONObject;

final class ConnectedCache extends SQLiteOpenHelper {
    ConnectedCache(Context context) {super(context,"gatel_connected.db",null,1);}

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE cache (scope TEXT NOT NULL, key TEXT NOT NULL, payload TEXT NOT NULL, PRIMARY KEY(scope,key))");
        db.execSQL("CREATE TABLE route_queue (id INTEGER PRIMARY KEY AUTOINCREMENT, scope TEXT NOT NULL, attendance INTEGER NOT NULL, payload TEXT NOT NULL)");
        db.execSQL("CREATE INDEX route_queue_scope ON route_queue(scope,attendance,id)");
    }
    @Override public void onUpgrade(SQLiteDatabase db,int oldVersion,int newVersion) {throw new IllegalStateException("Missing cache migration");}

    String get(String scope,String key) {
        try(var row=getReadableDatabase().rawQuery("SELECT payload FROM cache WHERE scope=? AND key=?",new String[]{scope,key})) {
            return row.moveToFirst()?row.getString(0):null;
        }
    }

    void put(String scope,String key,String value) {
        ContentValues fields=new ContentValues();
        fields.put("scope",scope);fields.put("key",key);fields.put("payload",value);
        if(getWritableDatabase().insertWithOnConflict("cache",null,fields,SQLiteDatabase.CONFLICT_REPLACE)==-1)
            throw new IllegalStateException("Cache write failed");
    }

    void remove(String scope,String key) {getWritableDatabase().delete("cache","scope=? AND key=?",new String[]{scope,key});}

    java.util.Set<String> pendingOperationIds() {
        java.util.Set<String> ids=new java.util.HashSet<>();
        try(var rows=getReadableDatabase().rawQuery("SELECT payload FROM cache WHERE key='pending'",null)) {
            while(rows.moveToNext()) ids.add(RemoteApi.object(rows.getString(0)
                    .getBytes(java.nio.charset.StandardCharsets.UTF_8)).optString("operation"));
        }
        return ids;
    }

    void addPoint(String scope,long attendance,JSONObject point) {
        SQLiteDatabase db=getWritableDatabase();
        db.beginTransaction();
        try {
            try(var row=db.rawQuery("SELECT count(*) FROM route_queue WHERE scope=?",new String[]{scope})) {
                if(row.moveToFirst() && row.getInt(0)>=1000)
                    throw new IllegalArgumentException("Antrean rute penuh. Sambungkan ke server sebelum merekam lagi.");
            }
            ContentValues fields=new ContentValues();
            fields.put("scope",scope);fields.put("attendance",attendance);fields.put("payload",point.toString());
            db.insertOrThrow("route_queue",null,fields);
            db.setTransactionSuccessful();
        } finally {db.endTransaction();}
    }

    record Point(long id,JSONObject data) {}
    List<Point> queued(String scope,long attendance) {
        ArrayList<Point> points=new ArrayList<>();
        try(var row=getReadableDatabase().rawQuery("SELECT id,payload FROM route_queue WHERE scope=? AND attendance=? ORDER BY id LIMIT 50",
                new String[]{scope,Long.toString(attendance)})) {
            while(row.moveToNext()) points.add(new Point(row.getLong(0),RemoteApi.object(
                    row.getString(1).getBytes(java.nio.charset.StandardCharsets.UTF_8))));
        }
        return points;
    }

    void dropPoints(String scope,long attendance) {
        getWritableDatabase().delete("route_queue","scope=? AND attendance=?",new String[]{scope,Long.toString(attendance)});
    }

    void removePoint(String scope,long row) {
        getWritableDatabase().delete("route_queue","scope=? AND id=?",new String[]{scope,Long.toString(row)});
    }
}
