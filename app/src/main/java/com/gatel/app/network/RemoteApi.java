package com.gatel.app.network;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import com.gatel.app.BuildConfig;
import com.gatel.app.models.User;
import java.io.IOException;
import java.security.KeyStore;
import java.util.Objects;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.RequestBody;
import okhttp3.ResponseBody;
import org.json.JSONObject;
import retrofit2.Call;
import retrofit2.Response;
import retrofit2.Retrofit;
import retrofit2.http.*;

final class RemoteApi {
    static final MediaType JSON=MediaType.get("application/json; charset=utf-8");
    private static final String KEY_ALIAS="gatel_backend_refresh_v1";
    private static final Object SESSION_LOCK=new Object();
    private static String activeEnvironment="",accessToken,refreshToken;
    private static User account;
    private static boolean persistent;
    private final SharedPreferences preferences;
    private final String environment;
    private final Transport transport;

    interface Transport {
        @GET Call<ResponseBody> get(@Url String url,@Header("Authorization") String auth);
        @POST Call<ResponseBody> post(@Url String url,@Header("Authorization") String auth,@Body RequestBody body);
        @PATCH Call<ResponseBody> patch(@Url String url,@Header("Authorization") String auth,@Body RequestBody body);
        @DELETE Call<ResponseBody> delete(@Url String url,@Header("Authorization") String auth);
    }

    static final class Problem extends IllegalArgumentException {
        final int status;
        final String code;
        Problem(int status,String code,String message) {super(message);this.status=status;this.code=code;}
        boolean unknownOutcome() {return status==0 || status>=500;}
    }

    RemoteApi(Context context) {
        preferences=context.getSharedPreferences("gatel_backend_session",Context.MODE_PRIVATE);
        String configured=BuildConfig.GATEL_API_URL;
        HttpUrl url=HttpUrl.parse(configured);
        if (url==null || !url.encodedPath().endsWith("/api/v1/") || url.query()!=null || url.fragment()!=null
                || !url.username().isEmpty() || !url.password().isEmpty()
                || !url.isHttps() && (!BuildConfig.DEBUG || !localHost(url.host()))) {
            environment="";
            transport=null;
            return;
        }
        environment=url.toString();
        transport=new Retrofit.Builder().baseUrl(url)
                .client(new OkHttpClient.Builder().followRedirects(false).followSslRedirects(false)
                        .retryOnConnectionFailure(false)
                        .callTimeout(25,java.util.concurrent.TimeUnit.SECONDS).build())
                .build().create(Transport.class);
    }

    private static boolean localHost(String host) {
        return host.equals("10.0.2.2") || host.equals("127.0.0.1") || host.equals("localhost")
                || host.equals(BuildConfig.GATEL_DEBUG_HOST) && host.matches("(?:10\\.|192\\.168\\.|172\\.(?:1[6-9]|2[0-9]|3[01])\\.)[0-9.]+");
    }

    String scope() {return environment;}
    User current() {synchronized(SESSION_LOCK){return environment.equals(activeEnvironment)?account:null;}}
    private String storedKey() {return "refresh@"+environment;}
    private void select() {
        if (environment.equals(activeEnvironment)) return;
        clearMemory();
        activeEnvironment=environment;
        loadRefresh();
    }

    User restore() {
        synchronized(SESSION_LOCK) {
            select();
            if (transport==null) return null;
            if (accessToken==null && refreshToken==null) loadRefresh();
            if (accessToken==null && refreshToken==null) return null;
            try {account=user(object(request("GET","auth/me",null,true)));return account;}
            catch (Problem failure) {if(failure.status==401){clear();return null;}throw failure;}
        }
    }

    User login(String identifier,String password,boolean remember) {
        synchronized(SESSION_LOCK) {
            select();
            JSONObject response=object(request("POST","auth/login",body(json("identifier",identifier,"password",password)),false));
            User identity=user(response.optJSONObject("user"));
            persistent=remember;
            applyTokens(response);
            account=identity;
            return identity;
        }
    }

    void logout() {
        synchronized(SESSION_LOCK) {
            select();
            try {if(accessToken!=null || refreshToken!=null) request("POST","auth/logout",body(json()),true);}
            catch (Problem ignored) { }
            finally {clear();}
        }
    }

    byte[] request(String method,String path,RequestBody body,boolean authenticated) {
        synchronized(SESSION_LOCK) {
            select();
            if (authenticated && accessToken==null) refresh();
            try {return send(method,path,body,authenticated?accessToken:null);}
            catch (Problem error) {
                if (!authenticated || error.status!=401) throw error;
                refresh();
                return send(method,path,body,accessToken);
            }
        }
    }

    private void refresh() {
        if (refreshToken==null) throw new Problem(401,"UNAUTHORIZED","Sesi berakhir. Silakan masuk.");
        try {applyTokens(object(send("POST","auth/refresh",body(json("refreshToken",refreshToken)),null)));}
        catch(Problem error){if(error.status==401)clear();throw error;}
    }

    private byte[] send(String method,String path,RequestBody body,String token) {
        if (transport==null) throw new Problem(0,"SERVER_CONFIG","Alamat server GATEL belum dikonfigurasi.");
        String auth=token==null?null:"Bearer "+token;
        Call<ResponseBody> call=switch(method) {
            case "GET" -> transport.get(path,auth);
            case "POST" -> transport.post(path,auth,Objects.requireNonNull(body));
            case "PATCH" -> transport.patch(path,auth,Objects.requireNonNull(body));
            case "DELETE" -> transport.delete(path,auth);
            default -> throw new IllegalArgumentException("Unsupported method");
        };
        try {
            Response<ResponseBody> response=call.execute();
            if (response.isSuccessful()) {
                try(ResponseBody result=response.body()) {return result==null?new byte[0]:result.bytes();}
            }
            try(ResponseBody rejected=response.errorBody()) {
                JSONObject error=rejected==null?null:object(rejected.bytes()).optJSONObject("error");
                throw new Problem(response.code(),error==null?"HTTP_ERROR":error.optString("code"),
                        error==null?"Permintaan belum berhasil. Coba lagi.":error.optString("message","Permintaan gagal."));
            }
        } catch(IOException failure) {
            throw new Problem(0,"NETWORK","Tidak dapat terhubung ke server. Coba lagi.");
        }
    }

    private void loadRefresh() {
        String stored=preferences.getString(storedKey(),null);
        if (stored==null) return;
        try {
            byte[] envelope=Base64.decode(stored,Base64.NO_WRAP);
            if(envelope.length<29) throw new IllegalStateException();
            Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE,key(),new GCMParameterSpec(128,envelope,0,12));
            cipher.updateAAD(environment.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            refreshToken=new String(cipher.doFinal(envelope,12,envelope.length-12),java.nio.charset.StandardCharsets.UTF_8);
            persistent=true;
        } catch(Exception invalid) {preferences.edit().remove(storedKey()).apply();}
    }

    private void applyTokens(JSONObject response) {
        String nextAccess=response.optString("accessToken"),nextRefresh=response.optString("refreshToken");
        if(nextAccess.isEmpty() || nextRefresh.isEmpty()) throw malformed();
        accessToken=nextAccess;
        refreshToken=nextRefresh;
        if (!persistent) {preferences.edit().remove(storedKey()).apply();return;}
        try {
            Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE,key());
            cipher.updateAAD(environment.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            byte[] encrypted=cipher.doFinal(nextRefresh.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            byte[] envelope=new byte[12+encrypted.length];
            System.arraycopy(cipher.getIV(),0,envelope,0,12);
            System.arraycopy(encrypted,0,envelope,12,encrypted.length);
            preferences.edit().putString(storedKey(),Base64.encodeToString(envelope,Base64.NO_WRAP)).commit();
        } catch(Exception failure) {preferences.edit().remove(storedKey()).apply();persistent=false;}
    }

    private static SecretKey key() throws Exception {
        KeyStore store=KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        if(store.getKey(KEY_ALIAS,null) instanceof SecretKey key) return key;
        KeyGenerator generator=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(KEY_ALIAS,KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256).build());
        return generator.generateKey();
    }

    private static void clearMemory() {account=null;accessToken=null;refreshToken=null;persistent=false;}
    private void clear() {clearMemory();preferences.edit().remove(storedKey()).commit();}
    static User user(JSONObject row) {
        if(row==null || row.optLong("id")<=0) throw malformed();
        return new User(row.optLong("id"),row.optString("identifier"),row.optString("name"),
                row.optString("email"),row.optString("role"),row.optString("photo"));
    }

    static RequestBody body(JSONObject value) {return RequestBody.create(value.toString(),JSON);}
    static JSONObject json(Object... fields) {
        JSONObject result=new JSONObject();
        try {for(int i=0;i<fields.length;i+=2) result.put((String)fields[i],fields[i+1]==null?JSONObject.NULL:fields[i+1]);}
        catch(org.json.JSONException invalid) {throw new IllegalArgumentException("Data permintaan tidak valid.");}
        return result;
    }

    static JSONObject object(byte[] data) {
        try {return new JSONObject(new String(data,java.nio.charset.StandardCharsets.UTF_8));}
        catch(org.json.JSONException invalid){throw malformed();}
    }
    static org.json.JSONArray array(byte[] data) {
        try {return new org.json.JSONArray(new String(data,java.nio.charset.StandardCharsets.UTF_8));}
        catch(org.json.JSONException invalid){throw malformed();}
    }
    static Problem malformed(){return new Problem(502,"SERVER_RESPONSE","Respons server tidak valid.");}
}
