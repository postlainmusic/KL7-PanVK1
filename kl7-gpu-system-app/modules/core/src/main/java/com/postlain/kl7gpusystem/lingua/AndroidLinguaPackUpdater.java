package com.postlain.kl7gpusystem.lingua;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Fail-closed OTA for translated data, not executable code or APK updates. */
public final class AndroidLinguaPackUpdater {
    private static final String TAG="PostlainLingua";
    private static final String ENDPOINT="https://postlain-lingua.postlain-music.workers.dev";
    // Ed25519 public SPKI. Private signing material never ships in the app or repository.
    private static final String PUBLIC_KEY="MCowBQYDK2VwAyEAR0moRq9GZ/pBk3tLdGBYe+AV09P5AWZ05xHhKZ4dD84=";
    private static final int MAX_HTTP_BYTES=512*1024;
    private final Context app;
    private final AndroidLinguaController owner;
    private final SharedPreferences prefs;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();

    AndroidLinguaPackUpdater(Context context,AndroidLinguaController controller,SharedPreferences preferences){
        app=context.getApplicationContext();owner=controller;prefs=preferences;
    }

    /** Cache is revalidated on every startup, including hash, signature and version. */
    void loadCached(){
        File directory=new File(app.getFilesDir(),"lingua-packs");
        File[] files=directory.listFiles();
        if(files==null)return;
        int checked=0;
        for(File file:files){
            if(++checked>64)break;
            if(!file.getName().matches("[A-Za-z0-9-]{2,64}\\.pllang") ||
               file.length()<32 || file.length()>MAX_HTTP_BYTES)continue;
            try{
                PackageData pack=parse(new String(Files.readAllBytes(file.toPath()),StandardCharsets.UTF_8));
                if(!file.getName().equals(pack.locale+".pllang") || !isAllowedVersion(pack))continue;
                if(android.os.Build.VERSION.SDK_INT>=33)owner.registerVerified(pack.locale,pack.messages);
            }catch(Exception bad){Log.w(TAG,"Cached catalog rejected: "+bad.getClass().getSimpleName());}
        }
    }

    void start(){worker.execute(()->{
        try{
            JSONObject index=new JSONObject(get("/v1/catalogs"));
            if(index.getInt("schema")!=1)throw new IllegalArgumentException("Unknown registry schema");
            JSONArray list=index.getJSONArray("locales");
            for(int i=0;i<Math.min(32,list.length());i++){
                if(Thread.currentThread().isInterrupted())break;
                try{
                    JSONObject advertised=list.getJSONObject(i);
                    String locale=LinguaRuntime.canonical(advertised.getString("locale"));
                    if(!locale.matches("[A-Za-z0-9-]{2,64}"))continue;
                    int version=advertised.getInt("version");
                    if(version<1 || version<=prefs.getInt(versionKey(locale),0))continue;
                    PackageData pack=parse(get("/v1/catalog/"+locale));
                    if(!locale.equals(pack.locale) || pack.version!=version || !isAllowedVersion(pack))
                        throw new SecurityException("Catalog replay or mismatch");
                    save(pack);
                    // Android presentation must only be mutated by its main-thread adapter.
                    new android.os.Handler(android.os.Looper.getMainLooper()).post(()->owner.registerVerified(pack.locale,pack.messages));
                }catch(Exception invalid){Log.w(TAG,"Remote catalog skipped: "+invalid.getClass().getSimpleName());}
            }
        }catch(Exception offline){Log.d(TAG,"Signed language update unavailable: "+offline.getClass().getSimpleName());}
    });}
    void shutdown(){worker.shutdownNow();}

    private static String versionKey(String tag){return "lingua.pack.version."+tag;}
    private static String hashKey(String tag){return "lingua.pack.hash."+tag;}
    private boolean isAllowedVersion(PackageData pack){
        int old=prefs.getInt(versionKey(pack.locale),0);
        if(pack.version<old)return false;
        String previous=prefs.getString(hashKey(pack.locale),"");
        return pack.version!=old || previous.isEmpty() || previous.equals(pack.sha256);
    }

    private String get(String path)throws Exception{
        URL url=new URL(ENDPOINT+path);
        if(!"https".equalsIgnoreCase(url.getProtocol()) ||
           !"postlain-lingua.postlain-music.workers.dev".equalsIgnoreCase(url.getHost()))
            throw new SecurityException("Untrusted pack origin");
        HttpURLConnection connection=(HttpURLConnection)url.openConnection();
        connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(5000);connection.setReadTimeout(5000);
        connection.setRequestProperty("Accept","application/json");
        try{
            if(connection.getResponseCode()!=200)throw new java.io.IOException("Catalog HTTP status");
            try(InputStream input=connection.getInputStream();ByteArrayOutputStream data=new ByteArrayOutputStream()){
                byte[] chunk=new byte[8192];int n;
                while((n=input.read(chunk))!=-1){
                    if(data.size()+n>MAX_HTTP_BYTES)throw new java.io.IOException("Catalog too large");
                    data.write(chunk,0,n);
                }
                return new String(data.toByteArray(),StandardCharsets.UTF_8);
            }
        }finally{connection.disconnect();}
    }

    private PackageData parse(String raw)throws Exception{
        JSONObject envelope=new JSONObject(raw);
        if(envelope.getInt("schema")!=1)throw new SecurityException("Unknown pack schema");
        String locale=LinguaRuntime.canonical(envelope.getString("locale"));
        int version=envelope.getInt("version");
        byte[] payload=Base64.getDecoder().decode(envelope.getString("payload"));
        String digest=envelope.getString("sha256");
        if(!LinguaPackVerifier.verify(locale,version,payload,digest,envelope.getString("signature"),PUBLIC_KEY))
            throw new SecurityException("Bad catalog signature");
        JSONObject decoded=new JSONObject(new String(payload,StandardCharsets.UTF_8));
        if(decoded.length()<1 || decoded.length()>10000)throw new SecurityException("Bad entry count");
        Map<String,String> entries=new LinkedHashMap<>();
        Iterator<String> keys=decoded.keys();
        while(keys.hasNext()){
            String key=keys.next();
            Object value=decoded.get(key);
            if(!(value instanceof String))throw new SecurityException("Invalid value type");
            entries.put(key,(String)value);
        }
        // Validate all keys and lengths before touching an active catalog.
        new LinguaRuntime().register(locale,entries);
        return new PackageData(locale,version,digest,raw,entries);
    }

    private void save(PackageData pack)throws Exception{
        File folder=new File(app.getFilesDir(),"lingua-packs");
        if(!folder.isDirectory() && !folder.mkdirs())throw new java.io.IOException("Pack folder unavailable");
        File target=new File(folder,pack.locale+".pllang");
        File pending=new File(folder,pack.locale+".pending");
        File backup=new File(folder,pack.locale+".backup");
        byte[] content=pack.envelope.getBytes(StandardCharsets.UTF_8);
        if(content.length>MAX_HTTP_BYTES)throw new SecurityException("Pack too large");
        try(FileOutputStream out=new FileOutputStream(pending)){
            out.write(content);out.flush();out.getFD().sync();
        }
        if(backup.exists()&&!backup.delete())throw new java.io.IOException("Stale backup");
        if(target.exists()&&!target.renameTo(backup))throw new java.io.IOException("Backup failure");
        if(!pending.renameTo(target)){
            if(backup.exists())backup.renameTo(target);
            throw new java.io.IOException("Atomic replacement failed");
        }
        if(!prefs.edit().putInt(versionKey(pack.locale),pack.version)
                      .putString(hashKey(pack.locale),pack.sha256).commit()){
            target.delete();if(backup.exists())backup.renameTo(target);
            throw new java.io.IOException("Version marker failed");
        }
        if(backup.exists())backup.delete();
    }

    private static final class PackageData {
        final String locale,sha256,envelope;
        final int version;
        final Map<String,String> messages;
        PackageData(String locale,int version,String sha256,String envelope,Map<String,String> messages){
            this.locale=locale;this.version=version;this.sha256=sha256;
            this.envelope=envelope;this.messages=messages;
        }
    }
}
