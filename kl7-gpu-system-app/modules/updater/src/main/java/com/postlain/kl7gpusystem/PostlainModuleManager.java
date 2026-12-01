package com.postlain.kl7gpusystem;

import android.app.Activity;
import com.postlain.platform.VerifiedPayload;
import android.content.Context;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;
import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.json.JSONArray;
import org.json.JSONObject;

/** Secure data/driver package provisioning. It does not grant Android execution privileges. */
public final class PostlainModuleManager {
    private static final String ENDPOINT="https://postlain-continuum.postlain-music.workers.dev/v3/android/developer/modules/manifest";
    private static final String PREFIX="https://postlain-continuum.postlain-music.workers.dev/v3/android/developer/modules/";
    // Development-channel pin. Rotate to a distinct module identity for production.
    private static final String PUBLIC_KEY="MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEaSjMIgL4uuSOHreUfmHnNlwm1iz+A0V/upqTc8D3zPEpmldixRa8atSRsJ02jGtlbylARBuxLBybb2wMWuEMdw==";
    private static final long CHECK_INTERVAL=2L*60*1000;
    private static final long MAX_PACKAGE=128L*1024*1024,MAX_PAYLOAD=110L*1024*1024;
    private static final ExecutorService IO=Executors.newSingleThreadExecutor(r->{
        Thread t=new Thread(r,"POSTLAIN-ModuleManager");t.setDaemon(true);return t;
    });
    private static final Handler MAIN=new Handler(Looper.getMainLooper());
    private static volatile boolean busy=false;
    private static volatile java.lang.ref.WeakReference<Activity> callbackOwner=new java.lang.ref.WeakReference<>(null);
    private static volatile Runnable activationCallback;
    public static void observeActivation(Activity activity,Runnable callback){
        callbackOwner=new java.lang.ref.WeakReference<>(activity);
        activationCallback=callback;
    }
    public static void stopObserving(Activity activity){
        if(callbackOwner.get()==activity){callbackOwner.clear();activationCallback=null;}
    }
    private PostlainModuleManager(){}

    private static SharedPreferences pref(Context c){
        return c.getApplicationContext().getSharedPreferences("postlain_modules",Context.MODE_PRIVATE);
    }
    public static boolean wifiOnly(Context c){return pref(c).getBoolean("wifi_only",false);}
    public static void toggleWifiOnly(Context c){
        pref(c).edit().putBoolean("wifi_only",!wifiOnly(c)).putLong("last_check",0).apply();
        PostlainModuleBackgroundJob.schedule(c);
    }
    public static String status(Context c){
        SharedPreferences p=pref(c);
        JSONObject stored=installed(c);
        return p.getString("state","NOT_INITIALIZED")+" · "+stored.length()+" installed · generation "+p.getInt("generation",0);
    }
    /** Read-only inventory of signed, installed modules. */
    public static String inventory(Context context){
        JSONObject entries=installed(context);
        String[] ids={"panvk-kl7","analyzer-rules","lingua-en","lingua-vi","theme-postlain","experience-postlain"};
        StringBuilder out=new StringBuilder(status(context)).append("\n");
        out.append("Device: ").append(deviceDescription()).append("\n");
        out.append("PanVK target: Mali-G57 MC2 / 0x90930010; GPU probe NOT VERIFIED\n\n");
        for(String id:ids){
            JSONObject item=entries.optJSONObject(id);
            if(item==null){
                out.append(id).append(" · NOT INSTALLED");
                if("panvk-kl7".equals(id))out.append(" · TECNO KL7 target");
                out.append("\n");continue;
            }
            File path=new File(item.optString("path",""));
            File data=new File(path,"driver".equals(item.optString("kind"))?"libvulkan_panfrost.so":"data.json");
            out.append(id).append(" · ").append(item.optString("version","unknown"))
                .append(integrityHealthy(context,id,item)?" · INTEGRITY OK":" · REPAIR REQUIRED").append("\n");
        }
        return out.toString();
    }
    private static void state(Context c,String value){
        pref(c).edit().putString("state",value).apply();
        PostlainLogger.info("modules","STATE",value);
    }
    public static boolean networkAllowed(Context context){
        if(!wifiOnly(context))return true;
        ConnectivityManager manager=context.getSystemService(ConnectivityManager.class);
        if(manager==null)return false;
        NetworkCapabilities capabilities=manager.getNetworkCapabilities(manager.getActiveNetwork());
        return capabilities!=null&&capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI);
    }
    private static JSONObject installed(Context context){
        try{return new JSONObject(pref(context).getString("installed","{}"));}
        catch(Exception error){return new JSONObject();}
    }
    private static String readLimited(String url)throws Exception {
        URL target=new URL(url);
        if(!"https".equals(target.getProtocol())||
           !"postlain-continuum.postlain-music.workers.dev".equals(target.getHost())||
           !"/v3/android/developer/modules/manifest".equals(target.getPath()))
            throw new SecurityException("Untrusted module catalog endpoint");
        HttpURLConnection connection=(HttpURLConnection)target.openConnection();
        connection.setConnectTimeout(12000);connection.setReadTimeout(25000);
        connection.setInstanceFollowRedirects(false);
        connection.setRequestProperty("Cache-Control","no-cache");
        connection.setRequestProperty("User-Agent","POSTLAIN-Console/Modules");
        try{
            if(connection.getResponseCode()!=200)throw new IOException("Module catalog HTTP "+connection.getResponseCode());
            try(InputStream in=new BufferedInputStream(connection.getInputStream());
                ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] buffer=new byte[4096];int n;
                while((n=in.read(buffer))!=-1){
                    out.write(buffer,0,n);
                    if(out.size()>128*1024)throw new IOException("Module catalog too large");
                }
                return out.toString(StandardCharsets.UTF_8.name());
            }
        }finally{connection.disconnect();}
    }
    private static JSONObject authenticatedManifest(String encoded)throws Exception{
        JSONObject envelope=new JSONObject(encoded);
        if(envelope.getInt("schema")!=1||!"ES256".equals(envelope.getString("algorithm"))||
           !"postlain-modules-v1".equals(envelope.getString("purpose")))
            throw new SecurityException("Wrong module envelope");
        byte[] payload=Base64.decode(envelope.getString("payload"),Base64.DEFAULT);
        byte[] signed=Base64.decode(envelope.getString("signature"),Base64.DEFAULT);
        if(payload.length>65536||signed.length>100)throw new SecurityException("Oversized signature envelope");
        PublicKey key=KeyFactory.getInstance("EC").generatePublic(new X509EncodedKeySpec(
            Base64.decode(PUBLIC_KEY,Base64.DEFAULT)));
        Signature verifier=Signature.getInstance("SHA256withECDSA");
        verifier.initVerify(key);verifier.update(payload);
        if(!verifier.verify(signed))throw new SecurityException("Module manifest signature rejected");
        JSONObject manifest=new JSONObject(new String(payload,StandardCharsets.UTF_8));
        if(manifest.getInt("schema")!=1||!"postlain-modules-v1".equals(manifest.getString("purpose"))||
           !"developer".equals(manifest.getString("channel"))||
           manifest.getLong("generation")<0||manifest.getLong("generation")>Integer.MAX_VALUE||
           manifest.getJSONArray("modules").length()>64)
            throw new SecurityException("Malformed signed module catalog");
        return manifest;
    }
    private static final String PANVK_PROFILE="tecno-kl7-mali-g57-mc2-v1";
    private static String hardwareIdentity(String input){
        return input==null?"":input.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]","");
    }
    private static String hardwareStatus(JSONObject module){
        if(!"panvk-kl7".equals(module.optString("id")))return "SUPPORTED";
        JSONObject hw=module.optJSONObject("hardware");
        if(hw==null)return "DRIVER_METADATA_MISSING";
        if(!PANVK_PROFILE.equals(hw.optString("profile"))||
           !"TECNO".equals(hw.optString("manufacturer"))||
           !"KL7".equals(hw.optString("device"))||
           !"Mali-G57 MC2".equals(hw.optString("gpu"))||
           !"0x90930010".equalsIgnoreCase(hw.optString("gpuId"))||
           !"Valhall".equals(hw.optString("architecture"))||
           !"Mali JM".equals(hw.optString("kernelInterface"))||
           !"r54p1".equals(hw.optString("uapiReference"))||
           !"unverified".equals(hw.optString("qualification")))
           return "DRIVER_METADATA_INVALID";
        if(!"TECNO".equals(hardwareIdentity(Build.MANUFACTURER)))return "MANUFACTURER_MISMATCH";
        if(!"KL7".equals(hardwareIdentity(Build.DEVICE))&&
           !"KL7".equals(hardwareIdentity(Build.PRODUCT))&&
           !"KL7".equals(hardwareIdentity(Build.MODEL))&&
           !"TECNOKL7".equals(hardwareIdentity(Build.MODEL))&&
           !"TECNOSPARK30PRO".equals(hardwareIdentity(Build.MODEL)))
           return "DEVICE_MISMATCH";
        // GPU-ID is a target declaration, not proof of GPU or kernel support.
        return "TARGET_MATCH_NATIVE_GPU_UNVERIFIED";
    }
    private static String deviceDescription(){
        return Build.MANUFACTURER+" "+Build.MODEL+"; device="+Build.DEVICE+
            "; product="+Build.PRODUCT+"; sdk="+Build.VERSION.SDK_INT;
    }
    private static String compatibilityStatus(JSONObject module){
        if(Build.VERSION.SDK_INT<module.optInt("minSdk",Integer.MAX_VALUE))return "SDK_TOO_OLD";
        boolean arm64=false;
        for(String abi:Build.SUPPORTED_ABIS)if("arm64-v8a".equals(abi))arm64=true;
        if(!arm64||!"arm64-v8a".equals(module.optString("abi")))return "ABI_MISMATCH";
        if("runtime".equals(module.optString("kind")))return "RUNTIME_NOT_SUPPORTED";
        return hardwareStatus(module);
    }
    private static boolean supported(JSONObject module){
        String reason=compatibilityStatus(module);
        if("panvk-kl7".equals(module.optString("id"))){
            if(reason.startsWith("TARGET_MATCH"))PostlainLogger.info("gpu","DRIVER_TARGET_MATCH",reason+" "+deviceDescription());
            else PostlainLogger.warn("gpu","DRIVER_TARGET_REJECTED",reason+" "+deviceDescription());
        }
        return "SUPPORTED".equals(reason)||"TARGET_MATCH_NATIVE_GPU_UNVERIFIED".equals(reason);
    }
    private static String requireId(JSONObject module)throws Exception{
        String id=module.getString("id"),version=module.getString("version");
        if(!id.matches("[a-z][a-z0-9-]{2,63}")||
           !version.matches("[0-9]{1,7}\\.[0-9]{1,7}\\.[0-9]{1,7}(?:-[a-z0-9.-]{1,24})?"))
            throw new SecurityException("Invalid module identifier");
        String url=module.getString("url");
        if(!url.startsWith(PREFIX)||!url.substring(PREFIX.length()).matches(
            "[0-9]{1,20}/[0-9]{1,10}/"+id+"/"+java.util.regex.Pattern.quote(version)+"\\.pkg"))
            throw new SecurityException("Untrusted module artifact URL");
        if(!module.getString("sha256").matches("[a-f0-9]{64}")||
           module.getLong("size")<256||module.getLong("size")>MAX_PACKAGE)
            throw new SecurityException("Invalid module artifact metadata");
        return id;
    }
    private static String hex(byte[] digest){
        StringBuilder result=new StringBuilder();
        for(byte b:digest)result.append(String.format(Locale.ROOT,"%02x",b&255));
        return result.toString();
    }
    private static String streamPayload(InputStream source,File destination,long limit)throws Exception{
        MessageDigest sha=MessageDigest.getInstance("SHA-256");long total=0;
        try(FileOutputStream out=new FileOutputStream(destination)){
            byte[] buffer=new byte[32768];int n;
            while((n=source.read(buffer))!=-1){
                total+=n;if(total>limit)throw new IOException("Module payload too large");
                sha.update(buffer,0,n);out.write(buffer,0,n);
            }
            out.getFD().sync();
        }
        if(total<1)throw new IOException("Empty module payload");
        return hex(sha.digest());
    }
    private static void deleteOwned(File folder)throws IOException{
        if(!folder.exists())return;
        if(java.nio.file.Files.isSymbolicLink(folder.toPath()))
            throw new IOException("Cannot clean linked module directory");
        if(folder.isDirectory()){
            File[] children=folder.listFiles();
            if(children==null)throw new IOException("Cannot enumerate module directory");
            for(File child:children)deleteOwned(child);
        }
        if(!folder.delete())throw new IOException("Cannot clean module path");
    }
    private static File preparePayload(File archive,File parent,JSONObject module)throws Exception{
        String id=module.getString("id"),version=module.getString("version");
        File candidate=new File(parent,id+"-"+version+".candidate");
        if(candidate.exists())deleteOwned(candidate);
        if(!candidate.mkdir())throw new IOException("Unable to stage extracted module");
        try(ZipFile zip=new ZipFile(archive)){
            if(zip.size()!=2)throw new SecurityException("Unexpected module ZIP entries");
            Set<String> entries=new HashSet<>();
            Enumeration<? extends ZipEntry> enumeration=zip.entries();
            while(enumeration.hasMoreElements()){
                ZipEntry entry=enumeration.nextElement();
                if(entry.isDirectory()||!entries.add(entry.getName())||
                   entry.getName().startsWith("/")||entry.getName().contains(".."))
                    throw new SecurityException("Untrusted module ZIP path");
            }
            ZipEntry metadata=zip.getEntry("module.json");
            if(metadata==null||metadata.getSize()>8192||metadata.getSize()<1)
                throw new SecurityException("Missing module metadata");
            JSONObject internal;
            try(InputStream input=zip.getInputStream(metadata);
                ByteArrayOutputStream output=new ByteArrayOutputStream()){
                byte[] buf=new byte[1024];int n;while((n=input.read(buf))!=-1){
                    output.write(buf,0,n);if(output.size()>8192)throw new SecurityException("Module metadata oversized");
                }
                internal=new JSONObject(output.toString(StandardCharsets.UTF_8.name()));
            }
            if(internal.getInt("schema")!=1||!id.equals(internal.getString("id"))||
               !version.equals(internal.getString("version"))||
               !module.getString("kind").equals(internal.getString("kind"))||
               !module.getString("activation").equals(internal.getString("activation")))
                throw new SecurityException("Module metadata mismatch");
            boolean driver="driver".equals(module.getString("kind"));
            String payload=driver?"payload/libvulkan_panfrost.so":"payload/data.json";
            if(!payload.equals(internal.getString("payload")))
                throw new SecurityException("Unsupported module payload");
            ZipEntry entry=zip.getEntry(payload);
            if(entry==null||entry.getSize()>MAX_PAYLOAD||entry.getSize()<1||
               !entries.contains(payload))throw new SecurityException("Missing module payload");
            File target=new File(candidate,driver?"libvulkan_panfrost.so":"data.json");
            String actual;
            try(InputStream input=zip.getInputStream(entry)){actual=streamPayload(input,target,MAX_PAYLOAD);}
            if(!actual.equals(internal.getString("payloadSha256"))||
               target.length()!=internal.getLong("payloadBytes"))
                throw new SecurityException("Module contents differ from package metadata");
            if(!driver){
                if(target.length()>8*1024*1024)throw new SecurityException("Data module too large");
                try(FileInputStream in=new FileInputStream(target)){
                    byte[] data=in.readNBytes((int)target.length());
                    new JSONObject(new String(data,StandardCharsets.UTF_8));
                }
            }
            if(driver){
                JSONObject outer=module.optJSONObject("hardware");
                JSONObject inner=internal.optJSONObject("hardware");
                if(outer==null||inner==null||!outer.toString().equals(inner.toString()))
                    throw new SecurityException("Driver hardware metadata mismatch");
                try(FileInputStream elf=new FileInputStream(target)){
                    byte[] header=elf.readNBytes(20);
                    if(header.length!=20||header[0]!=0x7f||header[1]!='E'||header[2]!='L'||header[3]!='F'||
                       header[4]!=2||header[5]!=1||(header[16]&255)!=3||
                       (header[18]&255)!=183)
                        throw new SecurityException("PanVK driver must be AArch64 ET_DYN ELF");
                }
            }
            if(!target.setReadOnly())throw new IOException("Module payload must be immutable");
            if(!candidate.setReadable(true,true))throw new IOException("Module directory not accessible");
            return candidate;
        }catch(Exception failure){
            try{deleteOwned(candidate);}catch(IOException ignored){}
            throw failure;
        }
    }
    private static void copyFile(File input,File output)throws IOException{
        try(FileInputStream src=new FileInputStream(input);FileOutputStream dst=new FileOutputStream(output)){
            byte[] bytes=new byte[65536];int n;while((n=src.read(bytes))!=-1)dst.write(bytes,0,n);
            dst.getFD().sync();
        }
    }
    private static String sharedFolder(JSONObject module){
        String type=module.optString("kind");
        if("driver".equals(type))return "Drivers";
        if("runtime".equals(type))return "Runtimes";
        if(module.optString("id").startsWith("lingua-"))return "Languages";
        if(module.optString("id").startsWith("theme-"))return "Themes";
        if(module.optString("id").startsWith("analyzer-"))return "Analyzer";
        return "Modules";
    }
    private static void mirror(Context context,File archive,JSONObject module,JSONObject all){
        if(!PostlainStorage.hasAllFilesAccess())return;
        try{
            PostlainStorage.ensure(context);
            File folder=new File(PostlainStorage.publicDataPath(),sharedFolder(module));
            if(!folder.isDirectory()&&!folder.mkdirs())throw new IOException("Module mirror directory missing");
            String id=module.getString("id"),filename=id+"-"+module.getString("version")+".pkg";
            File target=new File(folder,filename),temp=new File(folder,filename+".tmp");
            copyFile(archive,temp);
            if(target.exists()&&!target.delete())throw new IOException("Cannot replace module mirror");
            if(!temp.renameTo(target))throw new IOException("Cannot activate module mirror");
            File[] old=folder.listFiles();
            if(old!=null)for(File file:old)if(file.isFile()&&
                file.getName().startsWith(id+"-")&&file.getName().endsWith(".pkg")&&
                !file.getName().equals(filename))file.delete();
            File manifests=new File(PostlainStorage.publicDataPath(),"Manifests");
            if(!manifests.isDirectory())manifests.mkdirs();
            File tempManifest=new File(manifests,"installed.json.tmp");
            try(FileOutputStream out=new FileOutputStream(tempManifest)){
                out.write(all.toString(2).getBytes(StandardCharsets.UTF_8));out.getFD().sync();
            }
            File finalManifest=new File(manifests,"installed.json");
            if(finalManifest.exists()&&!finalManifest.delete())throw new IOException("Unable to replace installed manifest");
            if(!tempManifest.renameTo(finalManifest))throw new IOException("Unable to commit installed manifest");
        }catch(Exception failure){
            PostlainLogger.error("modules","MODULE_MIRROR_FAILED",failure);
        }
    }
    /** Only use app-owned, bounded, digest-verified payloads; metadata alone is not trust. */
    private static boolean integrityHealthy(Context context,String id,JSONObject entry){
        if(entry==null||id==null||!id.matches("[a-z][a-z0-9-]{2,63}"))return false;
        String version=entry.optString("version","");
        String digest=entry.optString("payloadSha256","");
        if(!version.matches("[0-9]{1,7}\\.[0-9]{1,7}\\.[0-9]{1,7}(?:-[a-z0-9.-]{1,24})?")||
           !digest.matches("[a-f0-9]{64}"))return false;
        try{
            File owned=context.getDir("postlain-module-code",Context.MODE_PRIVATE).getCanonicalFile();
            File expected=new File(owned,id+"-"+version).getCanonicalFile();
            File configured=new File(entry.optString("path","")).getCanonicalFile();
            if(!owned.equals(expected.getParentFile())||!expected.equals(configured))
                return false;
            File payload=new File(expected,"driver".equals(entry.optString("kind"))?
                "libvulkan_panfrost.so":"data.json");
            return VerifiedPayload.matches(payload,digest,MAX_PAYLOAD);
        }catch(Exception failure){
            PostlainLogger.warn("modules","MODULE_INTEGRITY_INVALID",id);
            return false;
        }
    }

    private static boolean verifiedActive(Context context,JSONObject module){
        JSONObject current=installed(context).optJSONObject(module.optString("id"));
        if(current==null||!module.optString("sha256").equals(current.optString("sha256")))return false;
        File dir=new File(current.optString("path",""));
        File data=new File(dir,"driver".equals(module.optString("kind"))?"libvulkan_panfrost.so":"data.json");
        return integrityHealthy(context,module.optString("id"),current);
    }
    private static File stagedArchive(Context context,JSONObject module)throws Exception{
        String id=requireId(module),version=module.getString("version");
        File folder=context.getDir("postlain-module-staging",Context.MODE_PRIVATE);
        File archive=new File(folder,id+"-"+version+".pkg");
        if(archive.isFile()){
            boolean valid=false;
            if(archive.length()==module.getLong("size")){
                MessageDigest hash=MessageDigest.getInstance("SHA-256");
                try(FileInputStream in=new FileInputStream(archive)){
                    byte[] buffer=new byte[65536];int read;
                    while((read=in.read(buffer))!=-1)hash.update(buffer,0,read);
                }
                valid=hex(hash.digest()).equals(module.getString("sha256"));
            }
            if(valid)return archive;
            if(!archive.delete())throw new IOException("Cannot remove corrupt staged module");
        }
        PostlainDownloadSession.download(module.getString("url"),archive,module.getString("sha256"),
            new PostlainDownloadSession.Listener(){
                @Override public void progress(long bytes,long total,double speed){}
                @Override public void reconnect(int attempt,long delay){}
            });
        return archive;
    }
    private static void install(Context context,JSONObject module,File archive,int generation)throws Exception{
        String id=requireId(module),version=module.getString("version");
        File modules=context.getDir("postlain-module-code",Context.MODE_PRIVATE);
        if("panvk-kl7".equals(id)&&
           !"TARGET_MATCH_NATIVE_GPU_UNVERIFIED".equals(hardwareStatus(module)))
            throw new SecurityException("PanVK target rejected: "+hardwareStatus(module));
        File candidate=preparePayload(archive,modules,module);
        File candidatePayload=new File(candidate,"driver".equals(module.getString("kind"))?
            "libvulkan_panfrost.so":"data.json");
        String payloadDigest=VerifiedPayload.sha256(candidatePayload,MAX_PAYLOAD);
        File active=new File(modules,id+"-"+version);
        JSONObject all=installed(context),previous=all.optJSONObject(id);
        File backup=new File(modules,id+"-"+version+".rollback");
        if(backup.exists())deleteOwned(backup);
        if(active.exists()&&!active.renameTo(backup))throw new IOException("Cannot protect previous module");
        if(!candidate.renameTo(active)){
            if(backup.exists()&&!backup.renameTo(active))
                PostlainLogger.warn("modules","RESTORE_FAILED",id);
            throw new IOException("Module activation rename failed");
        }
        JSONObject value=new JSONObject();
        value.put("version",version);value.put("sha256",module.getString("sha256"));
        value.put("kind",module.getString("kind"));value.put("path",active.getAbsolutePath());
        value.put("payloadSha256",payloadDigest);
        value.put("generation",generation);
        all.put(id,value);
        if(!pref(context).edit().putString("installed",all.toString())
            .putInt("generation",Math.max(pref(context).getInt("generation",0),generation)).commit()){
            deleteOwned(active);
            if(backup.exists()&&!backup.renameTo(active))
                PostlainLogger.warn("modules","RESTORE_FAILED",id);
            throw new IOException("Module registry could not be committed");
        }
        mirror(context,archive,module,all);
        // A committed registry is not runtime qualification. Retain the previous
        // installed payload so a later recovery path can restore it.
        File[] leftovers=modules.listFiles();
        if(leftovers!=null)for(File dir:leftovers){
            if(!dir.isDirectory()||java.nio.file.Files.isSymbolicLink(dir.toPath())||
               !dir.getName().startsWith(id+"-")||dir.equals(active))continue;
            if(previous!=null&&dir.getAbsolutePath().equals(previous.optString("path","")))continue;
            if(dir.getName().endsWith(".candidate")){
                try{deleteOwned(dir);}catch(IOException error){PostlainLogger.error("modules","MODULE_CLEANUP_FAILED",error);}
            }
        }
        String old=previous==null?"not installed":previous.optString("version","unknown");
        PostlainUpdateNotice.recordModule(context,id,old,version,module.optString("changelog",""));
        if(!archive.delete())PostlainLogger.warn("modules","STAGING_CLEANUP","Package retained for later cleanup");
        PostlainLogger.info("modules","ACTIVATED",id+" version "+version+" (driver gameplay unverified)");
    }
    public static JSONObject dataModule(Context context,String id){
        if(id==null||!id.matches("[a-z][a-z0-9-]{2,63}"))return null;
        JSONObject active=installed(context).optJSONObject(id);
        if(active==null||"driver".equals(active.optString("kind")))return null;
        File dir=new File(active.optString("path",""));
        File file=new File(dir,"data.json");
        if(!file.isFile()||file.length()<1||file.length()>8L*1024*1024)return null;
        if(!integrityHealthy(context,id,active)){
            PostlainLogger.warn("modules","DATA_MODULE_REPAIR_REQUIRED",id);
            return null;
        }
        try(FileInputStream in=new FileInputStream(file)){
            byte[] data=in.readNBytes((int)file.length());
            return new JSONObject(new String(data,StandardCharsets.UTF_8));
        }catch(Exception error){
            PostlainLogger.error("modules","DATA_MODULE_READ_FAILED",error);
            return null;
        }
    }
    public static String moduleVersion(Context context,String id){
        JSONObject active=installed(context).optJSONObject(id);
        return active==null?"bundled":active.optString("version","bundled");
    }
    public static String driverDirectory(Context context){
        JSONObject entry=installed(context).optJSONObject("panvk-kl7");
        if(entry==null)return null;
        File folder=new File(entry.optString("path",""));
        File library=new File(folder,"libvulkan_panfrost.so");
        return integrityHealthy(context,"panvk-kl7",entry)?folder.getAbsolutePath():null;
    }
    public static void prefetch(Context context,Runnable completion){
        if(context==null){completion.run();return;}
        if(busy||!PostlainUpdater.enabled(context)||!networkAllowed(context)){
            completion.run();return;
        }
        busy=true;
        IO.execute(()->{
            try{
                JSONObject manifest=authenticatedManifest(readLimited(ENDPOINT));
                int generation=manifest.getInt("generation");
                if(generation<pref(context).getInt("generation",0))
                    throw new SecurityException("Background manifest rollback");
                JSONArray modules=manifest.getJSONArray("modules");
                boolean pending=false,driverSeen=false,driverAccepted=false;
                for(int i=0;i<modules.length();i++)
                    if("panvk-kl7".equals(modules.getJSONObject(i).optString("id")))driverSeen=true;
                for(int i=0;i<modules.length();i++){
                    JSONObject module=modules.getJSONObject(i);
                    if(!supported(module))continue;
                    String id=requireId(module);
                    if("panvk-kl7".equals(id))driverAccepted=true;
                    if(verifiedActive(context,module))continue;
                    stagedArchive(context,module);
                    pending=true;
                }
                if(!driverSeen)PostlainLogger.warn("gpu","DRIVER_NOT_PUBLISHED","panvk-kl7 not in signed manifest");
                if(driverSeen&&!driverAccepted)PostlainLogger.warn("gpu","DRIVER_NOT_ELIGIBLE",deviceDescription());
                state(context,pending?"WAITING_FOR_IDLE":!driverSeen?"DRIVER_NOT_PUBLISHED":
                    !driverAccepted?"DRIVER_NOT_ELIGIBLE":"UP_TO_DATE");
            }catch(Exception error){
                PostlainLogger.error("modules","BACKGROUND_PREFETCH_FAILED",error);
                state(context,"BACKGROUND_RETRY");
            }finally{
                busy=false;completion.run();
            }
        });
    }
    public static void check(Activity activity,boolean manual){
        if(activity==null||activity.isDestroyed()||activity.isFinishing()||busy||
           !PostlainUpdater.enabled(activity))return;
        if(!networkAllowed(activity)){state(activity,"WAITING_FOR_NETWORK_POLICY");return;}
        long now=System.currentTimeMillis();
        if(!manual&&now-pref(activity).getLong("last_check",0)<CHECK_INTERVAL)return;
        busy=true;
        Context context=activity.getApplicationContext();
        IO.execute(()->{
            try{
                state(context,"CHECKING");
                JSONObject manifest=authenticatedManifest(readLimited(ENDPOINT));
                int generation=manifest.getInt("generation");
                if(generation<pref(context).getInt("generation",0))
                    throw new SecurityException("Module catalog generation rollback");
                JSONArray modules=manifest.getJSONArray("modules");
                boolean activated=false,driverSeen=false,driverAccepted=false,driverReady=false;
                for(int i=0;i<modules.length();i++)
                    if("panvk-kl7".equals(modules.getJSONObject(i).optString("id")))driverSeen=true;
                for(int i=0;i<modules.length();i++){
                    JSONObject module=modules.getJSONObject(i);
                    if(!supported(module))continue;
                    String id=requireId(module);
                    if("panvk-kl7".equals(id))driverAccepted=true;
                    if(verifiedActive(context,module)){
                        if("panvk-kl7".equals(id))driverReady=true;
                        continue;
                    }
                    state(context,"DOWNLOADING_"+id);
                    File archive=stagedArchive(context,module);
                    if(!PostlainUpdater.isSafeForModuleActivation()){
                        state(context,"WAITING_FOR_IDLE");
                        return;
                    }
                    state(context,"VERIFYING_"+id);
                    install(context,module,archive,generation);
                    if("panvk-kl7".equals(id))driverReady=true;
                    activated=true;
                }
                final boolean changed=activated;
                pref(context).edit().putLong("last_check",System.currentTimeMillis()).apply();
                if(!driverSeen)PostlainLogger.warn("gpu","DRIVER_NOT_PUBLISHED","panvk-kl7 not in signed manifest");
                if(driverSeen&&!driverAccepted)PostlainLogger.warn("gpu","DRIVER_NOT_ELIGIBLE",deviceDescription());
                state(context,!driverSeen?"DRIVER_NOT_PUBLISHED":
                    !driverAccepted?"DRIVER_NOT_ELIGIBLE":
                    !driverReady?"DRIVER_NOT_INSTALLED":"UP_TO_DATE");
                MAIN.post(()->{
                    if(!activity.isDestroyed()&&PostlainUpdater.isSafeForModuleActivation()){
                        if(changed&&callbackOwner.get()==activity&&activationCallback!=null)
                            activationCallback.run();
                        PostlainUpdateNotice.showPending(activity);
                    }
                });
            }catch(Exception error){
                state(context,"MODULE_UPDATE_FAILED");
                PostlainLogger.error("modules","MODULE_UPDATE_FAILED",error);
            }finally{busy=false;}
        });
    }
}
