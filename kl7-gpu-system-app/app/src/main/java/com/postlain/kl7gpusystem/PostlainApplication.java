package com.postlain.kl7gpusystem;

import android.app.ActivityManager;
import android.app.Application;
import android.app.ApplicationExitInfo;
import android.os.Build;
import java.util.List;

/** Initialize error capture before loading the native graphics libraries. */
public final class PostlainApplication extends Application {
    @Override public void onCreate(){
        super.onCreate();
        PostlainLogger.initialize(this);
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
                }
            }
            if(latest>last)getSharedPreferences("postlain_exit_records",MODE_PRIVATE)
                .edit().putLong("last",latest).apply();
        }catch(RuntimeException ex){PostlainLogger.error("launcher","EXIT_INFO_FAILED",ex);}
    }
}
