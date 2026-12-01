package com.postlain.kl7gpusystem;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.os.Build;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Inventory only. A hash or presence does not mean PanVK is safe for GTA V. */
final class RuntimeDriverInventory {
    private static final long LIMIT = 256L * 1024L * 1024L;
    private static final String NAME = "libvulkan_panfrost.so";
    private static final String ZIP_NAME = "lib/arm64-v8a/" + NAME;
    private RuntimeDriverInventory() {}

    private static String hex(byte[] bytes) {
        StringBuilder out=new StringBuilder(bytes.length*2);
        for(byte b:bytes)out.append(String.format(Locale.ROOT,"%02x",b&0xff));
        return out.toString();
    }

    private static String digest(InputStream stream) throws Exception {
        MessageDigest sha=MessageDigest.getInstance("SHA-256");
        byte[] chunk=new byte[16384];
        long total=0;
        for(int read;(read=stream.read(chunk))!=-1;) {
            total+=read;
            if(total>LIMIT)throw new IllegalStateException("Driver exceeds inventory limit");
            sha.update(chunk,0,read);
        }
        if(total<1024)throw new IllegalStateException("Driver file unexpectedly small");
        return hex(sha.digest())+" ("+total+" bytes)";
    }

    static String inspect(Context context) {
        StringBuilder output=new StringBuilder("POSTLAIN GPU DRIVER INVENTORY\n");
        output.append("Hardware: ").append(Build.MANUFACTURER).append(" ").append(Build.MODEL).append("\n");
        output.append("Drivers are not installed or executed by this check.\n");
        String modular=PostlainModuleManager.driverDirectory(context);
        if(modular!=null){
            try(InputStream input=new FileInputStream(new File(modular,NAME))){
                output.append("PanVK source: signed POSTLAIN private module\\n");
                output.append("PanVK SHA-256: ").append(digest(input)).append("\\n");
                output.append("PanVK GTA V qualification: NOT VERIFIED\\n");
                output.append("Stock Android Vulkan remains available.\\n");
                return output.toString();
            }catch(Exception error){
                PostlainLogger.error("gpu","MODULAR_DRIVER_INVENTORY",error);
            }
        }
        ApplicationInfo application=context.getApplicationInfo();
        File nativeFile=new File(application.nativeLibraryDir,NAME);
        try {
            String fingerprint;
            String source;
            if(nativeFile.isFile()&&nativeFile.canRead()){
                try(InputStream in=new FileInputStream(nativeFile)){fingerprint=digest(in);}
                source="APK private extracted library";
            }else{
                try(ZipFile zip=new ZipFile(application.sourceDir)) {
                    ZipEntry entry=zip.getEntry(ZIP_NAME);
                    if(entry==null){
                        output.append("PanVK: not present in inspected base APK\n");
                        output.append("Stock Android Vulkan: separately managed by OS\n");
                        return output.toString();
                    }
                    if(entry.getSize()>LIMIT)throw new IllegalStateException("Driver archive entry too large");
                    try(InputStream in=zip.getInputStream(entry)){fingerprint=digest(in);}
                }
                source="APK private packaged library";
            }
            output.append("PanVK source: ").append(source).append("\n");
            output.append("PanVK SHA-256: ").append(fingerprint).append("\n");
            output.append("PanVK GTA V qualification: NOT VERIFIED\n");
            output.append("Stock Vulkan fallback remains available via Android.\n");
            PostlainLogger.info("gpu","DRIVER_INVENTORY","PanVK package fingerprint checked; GTA unqualified");
        }catch(Exception failure){
            output.append("PanVK inventory: ").append(failure.getClass().getSimpleName())
                .append(" (no driver activated)\n");
            PostlainLogger.error("gpu","DRIVER_INVENTORY_FAILED",failure);
        }
        return output.toString();
    }
}
