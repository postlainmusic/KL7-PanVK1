package com.postlain.kl7gpusystem;

import android.os.Handler;
import android.os.Looper;
import android.util.AtomicFile;
import android.util.Base64;
import android.content.SharedPreferences;
import org.json.JSONObject;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Content-only firmware: signed declarative flags, two app-private slots and rollback.
 *  No Java, DEX, native libraries or arbitrary script execution from the network.
 */
final class PostlainFirmware {
    private static final String URL="https://postlain-continuum.postlain-music.workers.dev/v1/firmware";
    private static final String PUBLIC_KEY="MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEaSjMIgL4uuSOHreUfmHnNlwm1iz+A0V/upqTc8D3zPEpmldixRa8atSRsJ02jGtlbylARBuxLBybb2wMWuEMdw==";
    private static final String PREF="postlain_firmware";
    private static final long CHECK_INTERVAL_MS=5L*60*1000;
    private final ConsoleHost host;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final ExecutorService io=Executors.newSingleThreadExecutor();
    private boolean foreground;
    private boolean busy;
    private int generation;
    private boolean animationsEnabled=true;
    private boolean stopped;
    private final Runnable loop=new Runnable(){
        @Override public void run(){if(!foreground||stopped)return;check();ui.postDelayed(this,CHECK_INTERVAL_MS);}
    };
    private SharedPreferences prefs(){return host.getSharedPreferences(PREF,0);}
    PostlainFirmware(ConsoleHost host){this.host=host;}
    boolean animationsEnabled(){return animationsEnabled;}
    int generation(){return generation;}
    String state(){return prefs().getString("last_status","DEFAULT");}

    private File file(String slot){return new File(new File(host.getFilesDir(),"postlain-firmware"),"slot-"+slot+".json");}
    private static String other(String current){return "A".equals(current)?"B":"A";}

    private static final class Verified {
        final int generation;
        final boolean animations;
        final String envelope;
        Verified(int generation,boolean animations,String envelope){
            this.generation=generation;this.animations=animations;this.envelope=envelope;
        }
    }

    private Verified verify(String raw)throws Exception {
        if(raw==null||raw.length()>16384)throw new SecurityException("firmware_size");
        JSONObject envelope=new JSONObject(raw);
        if(envelope.getInt("schema")!=1||!"ES256".equals(envelope.getString("algorithm")))
            throw new SecurityException("firmware_protocol");
        byte[] payload=Base64.decode(envelope.getString("payload"),Base64.DEFAULT);
        byte[] signature=Base64.decode(envelope.getString("signature"),Base64.DEFAULT);
        if(payload.length>4096||signature.length>80)throw new SecurityException("firmware_payload_size");
        PublicKey publicKey=KeyFactory.getInstance("EC").generatePublic(new X509EncodedKeySpec(
            Base64.decode(PUBLIC_KEY,Base64.DEFAULT)));
        Signature verifier=Signature.getInstance("SHA256withECDSA");
        verifier.initVerify(publicKey);verifier.update(payload);
        if(!verifier.verify(signature))throw new SecurityException("firmware_signature");
        JSONObject config=new JSONObject(new String(payload,StandardCharsets.UTF_8));
        if(config.getInt("schema")!=1||!"developer".equals(config.getString("channel"))||
           !"on_idle".equals(config.getString("apply")))
            throw new SecurityException("firmware_schema");
        int next=config.getInt("generation");
        if(next<=0)throw new SecurityException("firmware_generation");
        if(!(config.opt("animation_enabled") instanceof Boolean))
            throw new SecurityException("firmware_flag_type");
        return new Verified(next,config.getBoolean("animation_enabled"),raw);
    }

    private Verified load(String slot){
        try {
            AtomicFile storage=new AtomicFile(file(slot));
            try(InputStream in=storage.openRead()){
                ByteArrayOutputStream out=new ByteArrayOutputStream();
                byte[] buffer=new byte[2048];int n;
                while((n=in.read(buffer))!=-1){if(out.size()+n>16384)throw new IOException("firmware_oversize");out.write(buffer,0,n);}
                return verify(out.toString(StandardCharsets.UTF_8.name()));
            }
        }catch(Exception ignored){return null;}
    }

    void boot(){
        SharedPreferences pref=prefs();
        String current=pref.getString("active","A");
        if(!"A".equals(current)&&!"B".equals(current))current="A";
        if(pref.getBoolean("trial",false)){
            int failures=pref.getInt("trial_boots",0)+1;
            if(failures>=2){
                String fallback=other(current);
                Verified valid=load(fallback);
                if(valid!=null){
                    current=fallback;
                    pref.edit().putString("active",fallback).putBoolean("trial",false)
                        .putInt("trial_boots",0).putString("last_status","ROLLBACK").commit();
                }else {
                    pref.edit().putBoolean("trial",false).putInt("trial_boots",0)
                        .putString("last_status","SAFE_DEFAULT").commit();
                }
            }else pref.edit().putInt("trial_boots",failures).commit();
        }
        Verified selected=load(current);
        if(selected==null){
            String fallback=other(current);
            selected=load(fallback);
            if(selected!=null)pref.edit().putString("active",fallback).putBoolean("trial",false).commit();
        }
        if(selected!=null){generation=selected.generation;animationsEnabled=selected.animations;}
        else{generation=0;animationsEnabled=true;}
    }

    void start(){
        if(stopped)return;
        foreground=true;
        ui.removeCallbacks(loop);ui.postDelayed(loop,15000);
        activateIfIdle();
        health();
    }
    void pause(){foreground=false;ui.removeCallbacks(loop);}
    void shutdown(){stopped=true;pause();io.shutdownNow();}
    void health(){
        if(prefs().getBoolean("trial",false)){
            ui.postDelayed(()->{
                if(stopped||!foreground)return;
                prefs().edit().putBoolean("trial",false).putInt("trial_boots",0)
                    .putString("last_status","HEALTHY").apply();
            },12000);
        }
    }
    void activateIfIdle(){
        if(stopped||!foreground||host.cinemaPlayerActive())return;
        String slot=prefs().getString("staged","");
        if(!"A".equals(slot)&&!"B".equals(slot))return;
        Verified item=load(slot);
        if(item==null||item.generation<=generation){
            prefs().edit().remove("staged").apply();return;
        }
        String current=prefs().getString("active","A");
        prefs().edit().putString("active",slot).remove("staged")
            .putBoolean("trial",true).putInt("trial_boots",0).putString("last_status","TRIAL").commit();
        generation=item.generation;animationsEnabled=item.animations;
        health();
    }
    private void check(){
        if(stopped||busy)return;
        busy=true;
        io.execute(()->{
            try{
                HttpURLConnection conn=(HttpURLConnection)new URL(URL).openConnection();
                conn.setConnectTimeout(7000);conn.setReadTimeout(10000);
                conn.setRequestProperty("Accept","application/json");
                String text;
                try {
                    if(conn.getResponseCode()!=200)throw new IOException("HTTP_"+conn.getResponseCode());
                    try(InputStream input=conn.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                        byte[] bytes=new byte[2048];int read;
                        while((read=input.read(bytes))!=-1){if(out.size()+read>16384)throw new IOException("firmware_response_oversize");out.write(bytes,0,read);}
                        text=out.toString(StandardCharsets.UTF_8.name());
                    }
                }finally{conn.disconnect();}
                Verified incoming=verify(text);
                if(incoming.generation<=generation||incoming.generation<=prefs().getInt("highest_seen",0))return;
                String active=prefs().getString("active","A");
                String target=other(active);
                File targetFile=file(target);
                File directory=targetFile.getParentFile();
                if(directory==null||(!directory.isDirectory()&&!directory.mkdirs()))throw new IOException("firmware_storage_unavailable");
                AtomicFile output=new AtomicFile(targetFile);
                FileOutputStream stream=null;
                try{
                    stream=output.startWrite();
                    stream.write(incoming.envelope.getBytes(StandardCharsets.UTF_8));
                    output.finishWrite(stream);stream=null;
                }catch(Exception failure){if(stream!=null)output.failWrite(stream);throw failure;}
                prefs().edit().putString("staged",target).putInt("highest_seen",incoming.generation)
                    .putString("last_status","STAGED").commit();
                ui.post(this::activateIfIdle);
            }catch(Exception ex){
                android.util.Log.w("POSTLAIN_FIRMWARE","Firmware check failed: "+ex.getClass().getSimpleName());
            }finally{busy=false;}
        });
    }
}
