package com.gatel.app.network;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import com.gatel.app.BuildConfig;
import com.gatel.app.media.AttendancePhotoStore;
import com.gatel.app.models.*;
import com.gatel.app.repositories.OperationalRepository;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.RequestBody;
import org.json.JSONArray;
import org.json.JSONObject;
import static com.gatel.app.network.RemoteApi.*;

public final class ConnectedOperations implements OperationalRepository {
    private static final MediaType JPEG=MediaType.get("image/jpeg");
    private final RemoteApi api;
    private final ConnectedCache cache;
    private final Context context;
    private final AttendancePhotoStore photos;
    private volatile boolean cached;
    private volatile boolean pendingOperation;

    public ConnectedOperations(Context context,AttendancePhotoStore photos) {
        this.context=context.getApplicationContext();
        this.photos=photos;
        api=new RemoteApi(context);
        cache=new ConnectedCache(this.context);
    }

    public User login(String id,String password,boolean remember) {return api.login(id,password,remember);}
    public User restore() {return api.restore();}
    public void logout() {api.logout();pendingOperation=false;cached=false;}
    public boolean cached() {return cached;}
    public String endpoint() {return api.scope();}
    public boolean hasSession() {return api.current()!=null;}
    public record Worker(long id,String name,String identifier) {
        public String label() {return name+" · "+identifier;}
    }
    public List<Worker> workers() {
        return items(page("admin/workers"),row->new Worker(row.optLong("id"),row.optString("name"),row.optString("identifier")));
    }
    public void register(String id,String name,String email,String password) {
        api.request("POST","auth/register",body(json("identifier",id,"name",name,"email",email,"password",password)),false);
    }

    private String scope() {
        User user=api.current();
        if(user==null) throw new IllegalArgumentException("Silakan masuk untuk melanjutkan.");
        return api.scope()+"|"+user.id;
    }

    private byte[] get(String path) {return api.request("GET",path,null,true);}
    private JSONObject write(String verb,String path,JSONObject data) {
        return object(api.request(verb,path,body(data),true));
    }
    private JSONArray page(String path) {
        JSONArray all=new JSONArray();
        for(int offset=0;offset<10000;offset+=100) {
            JSONArray rows=array(get(path+"?limit=100&offset="+offset));
            for(int i=0;i<rows.length();i++) all.put(rows.optJSONObject(i));
            if(rows.length()<100) break;
        }
        return all;
    }

    @Override public Snapshot snapshot() {
        User user=api.current();
        if(user==null) {
            try {user=api.restore();}
            catch(RemoteApi.Problem error) {throw error;}
        }
        if(user==null) return new Snapshot(null,java.util.Collections.emptyList(),java.util.Collections.emptyList(),java.util.Collections.emptyList(),0);
        String key=scope();
        pendingOperation=cache.get(key,"pending")!=null;
        JSONObject data;
        try {
            user=api.restore();
            if(user==null) return new Snapshot(null,java.util.Collections.emptyList(),java.util.Collections.emptyList(),java.util.Collections.emptyList(),0);
            data=json("locations",array(get("locations")),"attendance",page("attendances"),"activities",page("activities"),
                    "workerCount",user.role.equals("admin")?object(get("admin/dashboard")).optLong("workerCount"):0);
            cache.put(key,"snapshot",data.toString());
            cached=false;
        } catch(RemoteApi.Problem error) {
            String local=cache.get(key,"snapshot");
            if (!error.unknownOutcome() || local==null) throw error;
            data=object(local.getBytes(StandardCharsets.UTF_8));cached=true;
        }
        return new Snapshot(user,items(data.optJSONArray("locations"),ConnectedOperations::location),
                items(data.optJSONArray("attendance"),ConnectedOperations::attendance),
                items(data.optJSONArray("activities"),ConnectedOperations::activity),data.optLong("workerCount"));
    }

    @Override public void profile(String name,String email,String photo) {
        JSONObject data=json("name",name,"email",email);
        byte[] attachment=photo!=null && photo.startsWith("content:")?activityPhoto(Uri.parse(photo)):null;
        api.request("PATCH","users/me",attachment==null?body(data):multipart(data,RequestBody.create(attachment,JPEG)),true);
    }

    @Override public void saveLocation(AttendanceLocation item) {
        JSONObject params=json("name",item.name(),"address",item.address(),"latitude",item.latitude(),"longitude",item.longitude(),
                "radius",item.radius(),"arrival",item.arrival(),"departure",item.departure(),"tolerance",item.tolerance());
        JSONObject previous=item.id()>0?object(get("locations/"+item.id())):null;
        long id=item.id();
        if(previous==null) id=write("POST","locations",params).optLong("id");
        else if (item.active()) write("PATCH","locations/"+id,params);
        if (!item.active() || previous!=null && !previous.optBoolean("active"))
            write("PATCH","locations/"+id+"/status",json("active",item.active()));
        if(item.confirmed() && item.active())
            write("POST","locations/"+id+"/confirm",json("latitude",item.latitude(),"longitude",item.longitude()));
    }

    @Override public void saveActivity(long id,String title,String category,String description,String photo,
                                       long photoAddedAt,LocationFix fix) {
        JSONObject data=json("title",title,"category",category,"description",description);
        try {
            if(fix!=null) data.put("location",fix(fix));
            if(photoAddedAt>0) data.put("photoAddedAt",photoAddedAt);
        } catch(org.json.JSONException invalid) {throw malformed();}
        byte[] attachment=photo!=null && photo.startsWith("content:")?activityPhoto(Uri.parse(photo)):null;
        api.request(id>0?"PATCH":"POST",id>0?"activities/"+id:"activities",
                attachment==null?body(data):multipart(data,RequestBody.create(attachment,JPEG)),true);
    }

    private byte[] activityPhoto(Uri uri) {
        BitmapFactory.Options bounds=new BitmapFactory.Options();
        bounds.inJustDecodeBounds=true;
        try {
            try(var input=context.getContentResolver().openInputStream(uri)) {BitmapFactory.decodeStream(input,null,bounds);}
            if (bounds.outWidth<=0 || bounds.outHeight<=0) throw new IOException();
            int sample=1;
            while (Math.max(bounds.outWidth,bounds.outHeight)/sample>1440) sample*=2;
            BitmapFactory.Options options=new BitmapFactory.Options();options.inSampleSize=sample;
            try(var input=context.getContentResolver().openInputStream(uri);
                var output=new java.io.ByteArrayOutputStream()) {
                Bitmap bitmap=BitmapFactory.decodeStream(input,null,options);
                if(bitmap==null) throw new IOException();
                try {if(!bitmap.compress(Bitmap.CompressFormat.JPEG,85,output)) throw new IOException();}
                finally {bitmap.recycle();}
                return output.toByteArray();
            }
        } catch(IOException | SecurityException invalid) {throw new IllegalArgumentException("Foto aktivitas tidak dapat dibaca.");}
    }

    @Override public void deleteActivity(long id) {api.request("DELETE","activities/"+id,null,true);}
    @Override public void deleteAttendance(long id) {api.request("DELETE","attendances/"+id,null,true);}

    @Override public long confirm(VerificationAttempt attempt) {
        String scope=scope();
        var face=attempt.face();
        if(face==null || face.captureId==null || !attempt.real()) throw new IllegalArgumentException("GPS dan foto nyata wajib tersedia.");
        String saved=cache.get(scope,"pending");
        if(saved!=null) {
            JSONObject pending=object(saved.getBytes(StandardCharsets.UTF_8));
            long result=resolvePending();
            if(result>0 && face.captureId.equals(pending.optString("captureId"))) return result;
            if(result>0) throw new IllegalArgumentException("Presensi sebelumnya tersimpan. Muat ulang status presensi.");
        }
        long attendanceId=attempt.attendanceId();
        if(attendanceId>0) flush(scope,attendanceId);
        String operation=UUID.randomUUID().toString();
        JSONArray sensors=new JSONArray();
        for(SensorSnapshot item:attempt.sensors()) sensors.put(json("type",item.type().name(),"state",item.state().name(),
                "x",item.x(),"y",item.y(),"z",item.z(),"scalar",item.scalar(),"recordedAt",item.recordedAt(),
                "source",item.source(),"accuracy",item.accuracy()));
        JSONObject metadata=json("operationId",operation,"locationId",attempt.siteId(),"attemptId",attempt.attemptId(),
                "captureId",face.captureId,"sha256",face.sha256,"capturedAt",face.capturedAt,"requestedAt",face.requestedAt,
                "inferenceAt",face.processedAt,"faceCount",face.count,"gpsSource",attempt.gps().mock()?"DEMO":"REAL","cameraSource",face.cameraSource,
                "faceSource",face.faceSource,"gps",fix(attempt.gps()),"sensors",sensors);
        if(attendanceId>0) try {metadata.put("sessionId",attendanceId);}
        catch(org.json.JSONException impossible) {throw malformed();}
        File image=pendingPhoto(operation);
        try {
            File staged=photos.staged(face.captureId);
            if(staged.length()>4*1024*1024 || !AttendancePhotoStore.digest(staged).equals(face.sha256))
                throw new IOException();
            try(var input=new java.io.FileInputStream(staged);var output=new java.io.FileOutputStream(image)) {
                byte[] buffer=new byte[8192];
                for(int read;(read=input.read(buffer))!=-1;) output.write(buffer,0,read);
                output.getFD().sync();
            }
        } catch(IOException failure) {image.delete();throw new IllegalArgumentException("Foto presensi tidak dapat disiapkan.");}
        try {
            cache.put(scope,"pending",json("operation",operation,"captureId",face.captureId,"metadata",metadata,
                    "session",attendanceId).toString());
        } catch(RuntimeException failure) {image.delete();throw failure;}
        pendingOperation=true;
        return transmit(scope,operation,attendanceId,metadata);
    }

    public boolean pending() {return pendingOperation && api.current()!=null;}

    public long resolvePending() {
        String accountScope=scope();
        String stored=cache.get(accountScope,"pending");
        if(stored==null) return 0;
        JSONObject pending=object(stored.getBytes(StandardCharsets.UTF_8));
        String operation=pending.optString("operation");
        try {
            long result=object(get("operations/"+operation)).optLong("attendanceId");
            if(result<=0) throw malformed();
            clearPending(accountScope,operation);
            return result;
        } catch(RemoteApi.Problem failure) {
            if(failure.status!=404) throw failure;
            return transmit(accountScope,operation,pending.optLong("session"),pending.optJSONObject("metadata"));
        }
    }

    private long transmit(String scope,String operation,long attendance,JSONObject metadata) {
        File image=pendingPhoto(operation);
        if(!image.isFile() || metadata==null)
            throw new IllegalArgumentException("Foto pengiriman belum tersedia. Periksa kembali status presensi.");
        String path=attendance>0?"attendances/"+attendance+"/check-out":"attendances/check-in";
        try {
            long result=object(api.request("POST",path,multipart(metadata,RequestBody.create(image,JPEG)),true)).optLong("attendanceId");
            if(result<=0) throw malformed();
            clearPending(scope,operation);
            return result;
        } catch(RemoteApi.Problem failure) {
            if(failure.unknownOutcome()) throw new IllegalArgumentException("Status presensi belum diketahui. Periksa status sebelum mengirim ulang.");
            if(failure.status!=401 && failure.status!=429) clearPending(scope,operation);
            throw failure;
        }
    }

    private File pendingPhoto(String operation) {
        if(!AttendancePhotoStore.safeId(operation)) throw malformed();
        return new File(context.getFilesDir(),"gatel_pending_"+operation+".jpg");
    }
    private void clearPending(String scope,String operation) {
        cache.remove(scope,"pending");
        pendingOperation=false;
        pendingPhoto(operation).delete();
    }

    @Override public void appendRoute(long attendance,long segment,LocationFix location) {
        if(location.mock() || !Float.isFinite(location.accuracy()) || location.accuracy()<=0 || location.accuracy()>30) return;
        String scope=scope(), sequenceKey="sequence:"+attendance+":"+segment;
        String previous=cache.get(scope,sequenceKey);
        int sequence=previous==null?1:Integer.parseInt(previous)+1;
        cache.put(scope,sequenceKey,Integer.toString(sequence));
        JSONObject point=fix(location);
        try {point.put("pointId",UUID.randomUUID().toString()).put("segment",segment).put("sequence",sequence);}
        catch(org.json.JSONException invalid){throw malformed();}
        cache.addPoint(scope,attendance,point);
        try {flush(scope,attendance);} catch(IllegalArgumentException pending) {cached=true;}
    }

    private void flush(String scope,long attendance) {
        while (true) {
            List<ConnectedCache.Point> batch=cache.queued(scope,attendance);
            if(batch.isEmpty()) return;
            JSONArray payload=new JSONArray();
            for(var row:batch) payload.put(row.data());
            JSONObject response=write("POST","attendances/"+attendance+"/route-points",json("points",payload));
            JSONArray rejected=response.optJSONArray("rejected");
            if(rejected==null) throw malformed();
            java.util.HashSet<String> accepted=new java.util.HashSet<>();
            for(String kind:java.util.Arrays.asList("accepted","duplicates")) {
                JSONArray ids=response.optJSONArray(kind);
                if(ids==null) throw malformed();
                for(int i=0;i<ids.length();i++) accepted.add(ids.optString(i));
            }
            for(var row:batch) if(accepted.contains(row.data().optString("pointId"))) cache.removePoint(scope,row.id());
            if(rejected.length()>0 || accepted.size()!=batch.size())
                throw new IllegalArgumentException("Sebagian titik rute belum tersinkron. Coba lagi atau pilih buang titik tertunda.");
        }
    }

    public void discardQueued(long attendance) {cache.dropPoints(scope(),attendance);}

    @Override public List<LocationPoint> route(long attendance) {
        return items(page("attendances/"+attendance+"/route"),row->new LocationPoint(row.optDouble("latitude"),
                row.optDouble("longitude"),(float)row.optDouble("accuracy"),row.optLong("time"),0,row.optLong("segment")));
    }
    @Override public List<String> evidence(long attendance) {
        ArrayList<String> result=new ArrayList<>();
        for(AttendanceEvidence item:attendanceEvidence(attendance)) result.add(item.type());
        return result;
    }
    @Override public List<AttendanceEvidence> attendanceEvidence(long attendance) {
        return items(object(get("attendances/"+attendance+"/evidence")).optJSONArray("evidence"),row->
                new AttendanceEvidence(row.optString("type"),row.optString("gpsSource"),row.optString("cameraSource"),
                        row.optString("faceSource"),row.optString("photoId",null),row.optLong("photoCapturedAt"),
                        row.optInt("faceCount"),row.optBoolean("valid"),number(row,"latitude"),number(row,"longitude"),
                        row.optDouble("distance"),number(row,"accuracy")));
    }
    @Override public List<HistoricalSensor> sensorSnapshots(long attendance) {
        return items(object(get("attendances/"+attendance+"/evidence")).optJSONArray("sensors"),row->{
            JSONObject sensor=row.optJSONObject("snapshot");
            if(sensor==null) throw malformed();
            return new HistoricalSensor(row.optString("evidenceType"),new SensorSnapshot(
                    SensorSnapshot.Type.valueOf(sensor.optString("type")),SensorSnapshot.State.valueOf(sensor.optString("state")),
                    number(sensor,"x"),number(sensor,"y"),number(sensor,"z"),number(sensor,"scalar"),
                    sensor.optLong("recordedAt"),0,sensor.optString("source"),sensor.optInt("accuracy"),0));
        });
    }
    @Override public void recordSensorHistory(SensorSnapshot sample) {
        if(sample==null || !sample.wellFormed() || !BuildConfig.DEBUG && !"REAL".equals(sample.source()))
            throw new IllegalArgumentException("Data sensor tidak valid.");
        cache.recordSensorHistory(scope(),sample);
    }
    @Override public List<SensorSnapshot> sensorHistory(long fromInclusive,long toExclusive) {
        if(fromInclusive<0 || toExclusive<=fromInclusive)
            throw new IllegalArgumentException("Rentang riwayat sensor tidak valid.");
        return cache.sensorHistory(scope(),fromInclusive,toExclusive);
    }
    public Bitmap thumbnail(String id) {
        if(!AttendancePhotoStore.safeId(id)) return null;
        byte[] bytes=get("media/"+id);
        BitmapFactory.Options options=new BitmapFactory.Options();
        options.inJustDecodeBounds=true;
        BitmapFactory.decodeByteArray(bytes,0,bytes.length,options);
        int sample=1;
        while(Math.max(options.outWidth,options.outHeight)/sample>480) sample*=2;
        options.inJustDecodeBounds=false;
        options.inSampleSize=sample;
        return BitmapFactory.decodeByteArray(bytes,0,bytes.length,options);
    }

    public String csv(String query) {return new String(get("reports/attendance.csv"+query),StandardCharsets.UTF_8);}
    @Override public void reconcilePhotos() {
        long now=System.currentTimeMillis();
        photos.sweepStaging(now);
        var retained=cache.pendingOperationIds();
        File[] files=context.getFilesDir().listFiles();
        if(files==null) return;
        for(File file:files) {
            String name=file.getName();
            if(!name.startsWith("gatel_pending_") || !name.endsWith(".jpg")) continue;
            String id=name.substring(14,name.length()-4);
            if(AttendancePhotoStore.safeId(id) && !retained.contains(id)
                    && now-file.lastModified()>86400000L) file.delete();
        }
    }
    @Override public void recoverTracking() { }
    @Override public void tracking(String next,int interval) {
        byte[] payload=get("attendances/active");
        if ("null".equals(new String(payload,StandardCharsets.UTF_8))) throw new IllegalArgumentException("Presensi tidak aktif.");
        JSONObject row=object(payload);
        long attendance=row.optLong("id");
        if (!"running".equals(next) || !"running".equals(row.optString("tracking"))) {
            if (!"stopped".equals(row.optString("tracking"))) flush(scope(),attendance);
        }
        String action=switch(next) {
            case "running" -> "paused".equals(row.optString("tracking"))?"resume":"start";
            case "paused" -> "pause";
            default -> "stop";
        };
        write("POST","attendances/"+attendance+"/tracking/"+action,json("interval",interval));
    }

    private static JSONObject fix(LocationFix fix) {return json("latitude",fix.latitude(),"longitude",fix.longitude(),
            "accuracy",fix.accuracy(),"time",fix.time(),"mock",fix.mock());}
    private static RequestBody multipart(JSONObject data,RequestBody photo) {
        return new MultipartBody.Builder().setType(MultipartBody.FORM).addFormDataPart("metadata",data.toString())
                .addFormDataPart("photo","evidence.jpg",photo).build();
    }
    private static Double number(JSONObject row,String key) {return row.isNull(key)?null:row.optDouble(key);}
    private static <T> List<T> items(JSONArray source,java.util.function.Function<JSONObject,T> convert) {
        ArrayList<T> result=new ArrayList<>();
        if(source!=null) for(int i=0;i<source.length();i++) {
            JSONObject row=source.optJSONObject(i);
            if(row==null) throw malformed();
            result.add(convert.apply(row));
        }
        return result;
    }
    private static AttendanceLocation location(JSONObject row) {
        return new AttendanceLocation(row.optLong("id"),row.optString("name"),row.optString("address"),
                row.optDouble("latitude"),row.optDouble("longitude"),row.optInt("radius"),row.optString("arrival"),
                row.optString("departure"),row.optInt("tolerance"),row.optBoolean("active"),false,row.optBoolean("confirmed"));
    }
    private static Attendance attendance(JSONObject row) {
        return new Attendance(row.optLong("id"),row.optLong("userId"),row.optLong("locationId"),row.optString("identifier"),
                row.optString("worker"),row.optString("location"),row.optDouble("latitude"),row.optDouble("longitude"),
                row.optInt("radius"),row.optString("schedule"),row.optLong("start"),row.optLong("end"),row.optString("status"),
                row.optString("punctuality"),row.optLong("duration"),row.optString("tracking"),row.optLong("trackingStart"),
                row.optLong("tracked"),row.optInt("interval"),row.optLong("points"),row.optDouble("distance",0),
                row.optString("source"),row.optString("trackingSource"),row.optLong("segment"),0);
    }
    private static FieldActivity activity(JSONObject row) {
        return new FieldActivity(row.optLong("id"),row.optLong("attendanceId"),row.optString("title"),row.optString("category"),
                row.optString("description"),row.optString("photo"),row.optString("location"),row.optLong("created"),
                row.optLong("photoAddedAt"),number(row,"latitude"),number(row,"longitude"),row.optLong("locationTime"));
    }
}
