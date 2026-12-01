package com.postlain.kl7gpusystem;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.provider.OpenableColumns;
import org.json.JSONObject;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Personal-only import of a user-selected local APK. Never uploads, publishes,
 * installs or executes third-party code. Native integration requires the original
 * Android lifecycle/JNI bridge and independent compatibility validation.
 */
final class RuntimePersonalImporter {
    static final int REQUEST_APK=4931;
    private static final long MAX_APK=200L*1024L*1024L;
    // This exact baseline was SHA-256 verified from the user-supplied APK.
    private static final String AUDITED_APK_SHA256=
        "40e574286ea7123302807cc7989b66d980943df25861e5db28a780216daaab14";
    private static final long MAX_ENTRY=110L*1024L*1024L;
    private static final String[] LIBRARIES={
        "libgtav.so","libfzvulkan.so","libngtr.so","libhook_impl.so",
        "libfile_redirect_hook.so","libgsl_alloc_hook.so","libmain_hook.so"
    };
    private RuntimePersonalImporter(){}

    static void pick(FeatureHost host) {
        Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.setType("application/vnd.android.package-archive");
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try{host.startActivityForResult(intent,REQUEST_APK);}
        catch(RuntimeException unavailable){
            host.showInfo("GAME RUNTIME","Android cannot select the local APK file.");
        }
    }

    static boolean onResult(FeatureHost host,int requestCode,int resultCode,Intent data) {
        if(requestCode!=REQUEST_APK)return false;
        if(resultCode!=Activity.RESULT_OK||data==null||data.getData()==null)return true;
        Uri source=data.getData();
        new Thread(()->{
            String result=importLocal(host,source);
            host.runOnUiThread(()->{
                if(!host.isDestroyed()&&!host.isFinishing())host.showInfo("PERSONAL RUNTIME",result);
            });
        },"Postlain-Local-Runtime-Importer").start();
        return true;
    }

    private static String fingerprint(InputStream source,long limit) throws Exception {
        MessageDigest md=MessageDigest.getInstance("SHA-256");
        byte[] buffer=new byte[65536];long bytes=0;int amount;
        while((amount=source.read(buffer))!=-1){
            bytes+=amount;
            if(bytes>limit)throw new IllegalArgumentException("File exceeds import limit");
            md.update(buffer,0,amount);
        }
        StringBuilder out=new StringBuilder(64);
        for(byte b:md.digest())out.append(String.format(Locale.ROOT,"%02x",b&0xff));
        return out.toString();
    }

    static String importLocal(FeatureHost host,Uri source) {
        File folder=new File(host.getNoBackupFilesDir(),"runtime-import");
        File staging=new File(folder,"gtav-personal.apk.staging");
        File target=new File(folder,"gtav-personal.apk");
        try {
            if(!folder.isDirectory()&&!folder.mkdirs())throw new IllegalStateException("Cannot create private folder");
            MessageDigest md=MessageDigest.getInstance("SHA-256");
            byte[] buf=new byte[65536];
            long size=0;
            try(InputStream in=host.getContentResolver().openInputStream(source);
                OutputStream out=new FileOutputStream(staging)){
                if(in==null)throw new IllegalArgumentException("APK unavailable");
                int n;
                while((n=in.read(buf))!=-1){
                    size+=n;
                    if(size>MAX_APK)throw new IllegalArgumentException("APK exceeds 200MB");
                    out.write(buf,0,n);md.update(buf,0,n);
                }
            }
            if(size<1000000)throw new IllegalArgumentException("APK unexpectedly small");
            StringBuilder hex=new StringBuilder();
            for(byte b:md.digest())hex.append(String.format(Locale.ROOT,"%02x",b&0xff));
            if(!AUDITED_APK_SHA256.equals(hex.toString()))
                throw new IllegalArgumentException(
                    "Different APK build. Expected the exact NGLauncher version audited for POSTLAIN.");
            JSONObject libraries=new JSONObject();
            try(ZipFile archive=new ZipFile(staging)){
                if(archive.getEntry("AndroidManifest.xml")==null||
                   archive.getEntry("classes.dex")==null)
                    throw new IllegalArgumentException("Not a complete Android APK");
                for(String library:LIBRARIES) {
                    String entryName="lib/arm64-v8a/"+library;
                    ZipEntry entry=archive.getEntry(entryName);
                    if(entry==null||entry.isDirectory())
                        throw new IllegalArgumentException("Missing required native library: "+library);
                    if(entry.getSize()<64||entry.getSize()>MAX_ENTRY)
                        throw new IllegalArgumentException("Invalid native library size: "+library);
                    // ELF64, little endian, AArch64 e_machine=183.
                    try(InputStream input=archive.getInputStream(entry)){
                        byte[] header=new byte[20];
                        int used=0;
                        while(used<header.length){
                            int n=input.read(header,used,header.length-used);
                            if(n<0)break;
                            used+=n;
                        }
                        if(used!=header.length||header[0]!=0x7f||
                           header[1]!='E'||header[2]!='L'||header[3]!='F'||
                           header[4]!=2||header[5]!=1||
                           (header[18]&0xff)!=183||header[19]!=0)
                            throw new IllegalArgumentException("Not ARM64 ELF: "+library);
                    }
                    // Hash each member with bounded streaming; never extract executable code.
                    try(InputStream input=archive.getInputStream(entry)){
                        libraries.put(library,new JSONObject()
                            .put("sha256",fingerprint(input,MAX_ENTRY))
                            .put("bytes",entry.getSize()));
                    }
                }
            }
            // Keep original libraries byte-for-byte, in app-private read-only storage.
            // Android's standard NativeActivity loader can resolve the user's own
            // libraries through a dedicated class-loader search path.
            File nativeDir=new File(folder,"native");
            if(!nativeDir.isDirectory()&&!nativeDir.mkdirs())
                throw new IllegalStateException("Cannot create private native directory");
            try(ZipFile archive=new ZipFile(staging)){
                for(String library:LIBRARIES){
                    File destination=new File(nativeDir,library);
                    File temp=new File(nativeDir,library+".new");
                    ZipEntry entry=archive.getEntry("lib/arm64-v8a/"+library);
                    try(InputStream in=archive.getInputStream(entry);
                        OutputStream out=new FileOutputStream(temp)){
                        byte[] data=new byte[65536];long length=0;int amount;
                        while((amount=in.read(data))!=-1){
                            length+=amount;
                            if(length>MAX_ENTRY)
                                throw new IllegalArgumentException("Oversized engine library");
                            out.write(data,0,amount);
                        }
                        if(length!=entry.getSize())
                            throw new IllegalArgumentException("Truncated native library: "+library);
                    }
                    if(!temp.setReadOnly())
                        throw new IllegalStateException("Cannot make engine read-only");
                    if(!temp.renameTo(destination))
                        throw new IllegalStateException("Cannot stage private library: "+library);
                }
            }
            // Keep original artwork in personal private storage. No game art
            // or copyrighted runtime is committed or redistributed by POSTLAIN.
            try(ZipFile artworkZip=new ZipFile(staging)){
                File artDir=new File(folder,"artwork");
                if(artDir.isDirectory()||artDir.mkdirs()){
                    extractArtwork(artworkZip,"assets/t2/flat-art/michael.webp",
                        new File(artDir,"michael.webp"));
                    extractArtwork(artworkZip,"assets/t2/img/gtav-title.png",
                        new File(artDir,"title.png"));
                }
            }catch(Exception artworkError){
                PostlainLogger.warn("runtime","ARTWORK_IMPORT",
                    "Original personal cover unavailable: "+artworkError.getClass().getSimpleName());
            }
            if(!staging.setReadOnly())throw new IllegalStateException("Cannot protect imported APK");
            if(!staging.renameTo(target))throw new IllegalStateException("Cannot activate imported APK");
            JSONObject manifest=new JSONObject()
                .put("format","POSTLAIN_PERSONAL_GTA_NATIVE_INVENTORY_V1")
                .put("apkSha256",hex.toString())
                .put("size",size)
                .put("nativeLibraries",libraries)
                .put("nativeActivityBootstrap",true)
                .put("executableReady",false)
                .put("reason","NativeActivity bootstrap integrated; GTA gameplay on KL7 not yet verified");
            File tmp=new File(folder,"manifest.json.staging");
            try(OutputStream out=new FileOutputStream(tmp)){
                out.write(manifest.toString(2).getBytes(java.nio.charset.StandardCharsets.UTF_8));
            }
            if(!tmp.renameTo(new File(folder,"manifest.json")))
                throw new IllegalStateException("Could not write runtime manifest");
            PostlainLogger.info("runtime","PERSONAL_IMPORT","source APK inventoried in private storage; execution not enabled");
            return "Personal APK imported, all seven native libraries verified.\n"+
                "POSTLAIN NativeActivity bridge is ready for experimental Play. "+
                "Actual GTA V gameplay on KL7 remains unverified. No game binary was uploaded.";
        }catch(Exception failure){
            PostlainLogger.error("runtime","PERSONAL_IMPORT_FAILED",failure);
            return "Local APK import failed: "+failure.getMessage();
        }finally{if(staging.exists())staging.delete();}
    }

    static void launch(FeatureHost host,Uri gameFolder,String gameType){
        if(!imported(host)){
            host.showInfo("GAME RUNTIME","Import the personal engine APK first.");
            return;
        }
        if(!RuntimeHostFolderAccess.allowed(gameFolder)){
            host.showInfo("GAME RUNTIME","Grant access to your GTA V game folder.");
            return;
        }
        android.content.Intent intent=new android.content.Intent();
        intent.setClassName(host.getPackageName(),
            "com.thegwchr.fuzzy.GTAVNativeActivity");
        if("content".equalsIgnoreCase(gameFolder.getScheme())){
            intent.setData(gameFolder);
            intent.setClipData(android.content.ClipData.newUri(
                host.getContentResolver(),"GTA V game data",gameFolder));
            intent.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);
        }else{
            // Never send file:// URIs between Android processes (StrictMode).
            intent.putExtra("com.postlain.runtime.GAME_FOLDER_PATH",gameFolder.getPath());
        }
        intent.putExtra("com.postlain.runtime.GAME_TYPE",gameType);
        try{
            PostlainLogger.info("runtime","NATIVE_BOOTSTRAP","Original personal engine NativeActivity requested");
            host.startActivity(intent);
        }catch(RuntimeException failure){
            PostlainLogger.error("runtime","NATIVE_ACTIVITY_FAILED",failure);
            host.showInfo("GAME RUNTIME",
                "Original engine could not be started: "+failure.getClass().getSimpleName());
        }
    }

    private static void extractArtwork(ZipFile archive,String key,File destination)
            throws Exception {
        ZipEntry entry=archive.getEntry(key);
        if(entry==null||entry.isDirectory()||entry.getSize()<1024||
           entry.getSize()>3L*1024*1024)return;
        try(InputStream input=archive.getInputStream(entry);
            OutputStream out=new FileOutputStream(destination)){
            byte[] buffer=new byte[8192];long count=0;int n;
            while((n=input.read(buffer))!=-1){
                count+=n;
                if(count>3L*1024*1024)
                    throw new IllegalArgumentException("Original artwork exceeds limit");
                out.write(buffer,0,n);
            }
            if(count!=entry.getSize())
                throw new IllegalArgumentException("Original artwork is incomplete");
        }
    }

    static boolean imported(android.content.Context host) {
        File base=new File(host.getNoBackupFilesDir(),"runtime-import");
        if(!new File(base,"gtav-personal.apk").isFile()||
           !new File(base,"manifest.json").isFile())return false;
        File nativeDir=new File(base,"native");
        for(String lib:LIBRARIES){
            File file=new File(nativeDir,lib);
            if(!file.isFile()||file.length()<64||file.canWrite())return false;
        }
        return true;
    }
}
