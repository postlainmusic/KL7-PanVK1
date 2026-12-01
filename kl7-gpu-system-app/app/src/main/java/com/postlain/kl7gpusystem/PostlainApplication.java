package com.postlain.kl7gpusystem;

import android.app.ActivityManager;
import android.app.Application;
import android.app.ApplicationExitInfo;
import android.os.Build;
import java.util.List;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.security.MessageDigest;
import java.util.Locale;

/** Initialize error capture before loading the native graphics libraries. */
public final class PostlainApplication extends Application {
    @Override public void onCreate(){
        super.onCreate();
        com.postlain.kl7gpusystem.lingua.CoreModuleCatalog.install(
            new com.postlain.kl7gpusystem.lingua.CoreModuleCatalog.Provider() {
                @Override public String moduleVersion(android.content.Context c,String id) {
                    return PostlainModuleManager.moduleVersion(c,id);
                }
                @Override public org.json.JSONObject dataModule(android.content.Context c,String id) {
                    return PostlainModuleManager.dataModule(c,id);
                }
            });
        PostlainLogger.initialize(this);
        String currentProcess=Application.getProcessName();
        if(currentProcess!=null&&currentProcess.equals(getPackageName()+":game"))
            installPersonalResources();
        previousProcessExits();
        final String processName=Application.getProcessName();
        final boolean isRuntime=processName!=null &&
            (processName.endsWith(":postlain_runtime")||processName.endsWith(":game"));
        Thread.UncaughtExceptionHandler previous=Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread,exception)->{
            try{PostlainLogger.fatal(isRuntime?"runtime":"launcher",
                "UNCAUGHT_EXCEPTION",exception);}
            catch(Throwable ignored){}
            if(previous!=null)previous.uncaughtException(thread,exception);
            else android.os.Process.killProcess(android.os.Process.myPid());
        });
    }
    private android.content.res.loader.ResourcesLoader personalResources;
    private android.content.res.loader.ResourcesProvider personalProvider;
    private void installPersonalResources() {
        if(android.os.Build.VERSION.SDK_INT<30)return;
        File apk=new File(getNoBackupFilesDir(),"runtime-import/gtav-personal.apk");
        if(!apk.isFile()||apk.canWrite())return;
        try(android.os.ParcelFileDescriptor descriptor=android.os.ParcelFileDescriptor.open(
                apk,android.os.ParcelFileDescriptor.MODE_READ_ONLY)){
            personalProvider=android.content.res.loader.ResourcesProvider.loadFromApk(descriptor);
            personalResources=new android.content.res.loader.ResourcesLoader();
            personalResources.addProvider(personalProvider);
            getResources().addLoaders(personalResources);
            PostlainLogger.info("runtime","ORIGINAL_ASSETS_LOADED","Original personal APK resource provider attached");
        }catch(Exception failure){
            PostlainLogger.error("runtime","ORIGINAL_ASSETS_FAILED",failure);
        }
    }

    private void previousProcessExits(){
        if(Build.VERSION.SDK_INT<Build.VERSION_CODES.R)return;
        try{
            ActivityManager manager=getSystemService(ActivityManager.class);
            if(manager==null)return;
            long last=getSharedPreferences("postlain_exit_records",MODE_PRIVATE).getLong("last",0L);
            long latest=last;
            List<ApplicationExitInfo> history=manager.getHistoricalProcessExitReasons(getPackageName(),0,12);
            for(int i=history.size()-1;i>=0;i--){
                ApplicationExitInfo item=history.get(i);
                if(item.getTimestamp()<=last)continue;
                latest=Math.max(latest,item.getTimestamp());
                int reason=item.getReason();
                if(reason==ApplicationExitInfo.REASON_CRASH||
                   reason==ApplicationExitInfo.REASON_CRASH_NATIVE||
                   reason==ApplicationExitInfo.REASON_ANR||
                   reason==ApplicationExitInfo.REASON_LOW_MEMORY){
                    String exitedProcess=item.getProcessName();
                    boolean runtimeProcess=exitedProcess!=null&&
                        (exitedProcess.endsWith(":game")||
                         exitedProcess.endsWith(":postlain_runtime"));
                    PostlainLogger.warn(runtimeProcess?"runtime":"launcher",
                        "PREVIOUS_PROCESS_EXIT","Android reason="+reason+
                        " importance="+item.getImportance()+" timestamp="+item.getTimestamp());
                    if(reason==ApplicationExitInfo.REASON_CRASH_NATIVE)
                        collectNativeTombstone(item,runtimeProcess?"runtime":"launcher");
                }
            }
            if(latest>last)getSharedPreferences("postlain_exit_records",MODE_PRIVATE)
                .edit().putLong("last",latest).apply();
        }catch(RuntimeException ex){PostlainLogger.error("launcher","EXIT_INFO_FAILED",ex);}
    }

    /**
     * Capture a bounded copy of our own Android native crash trace. Keep raw
     * tombstones private and transmit only a safe fingerprint through normal
     * consent-based diagnostics. Android may return a protobuf tombstone.
     */
    private void collectNativeTombstone(ApplicationExitInfo item,String component){
        try(InputStream stream=item.getTraceInputStream()){
            if(stream==null){
                PostlainLogger.warn(component,"NATIVE_TOMBSTONE_UNAVAILABLE",
                    "Android did not supply a crash trace");
                return;
            }
            File directory=new File(getFilesDir(),"postlain-diagnostics/tombstones");
            if(!directory.isDirectory()&&!directory.mkdirs())return;
            File file=new File(directory,"crash-"+item.getTimestamp()+"-"+item.getPid()+".bin");
            MessageDigest digest=MessageDigest.getInstance("SHA-256");
            long size=0;
            boolean truncated=false;
            try(FileOutputStream output=new FileOutputStream(file)){
                byte[] chunk=new byte[8192];int count;
                while((count=stream.read(chunk))!=-1){
                    if(size+count>256*1024){
                        int remaining=(int)(256*1024-size);
                        if(remaining>0){output.write(chunk,0,remaining);digest.update(chunk,0,remaining);size+=remaining;}
                        truncated=true;break;
                    }
                    output.write(chunk,0,count);
                    digest.update(chunk,0,count);
                    size+=count;
                }
            }
            StringBuilder sha=new StringBuilder(64);
            for(byte b:digest.digest())sha.append(String.format(Locale.ROOT,"%02x",b&0xff));
            PostlainLogger.warn(component,"NATIVE_TOMBSTONE_CAPTURED",
                "Private Android trace bytes="+size+" sha256="+sha+
                    " truncated="+truncated+" pid="+item.getPid());
        }catch(Exception failure){
            PostlainLogger.error(component,"NATIVE_TOMBSTONE_FAILED",failure);
        }
    }
}
