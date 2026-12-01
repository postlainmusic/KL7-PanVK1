package com.postlain.kl7gpusystem;

import android.app.Service;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Message;
import android.os.Messenger;
import android.os.Process;
import android.os.RemoteException;

/** Process-separated runtime preparation. Does not execute GTA V binaries. */
public final class PostlainRuntimeService extends Service {
    private static final boolean GPU_PROBE_AVAILABLE;
    static {
        boolean loaded=false;
        try { System.loadLibrary("kl7probe"); loaded=true; }
        catch(UnsatisfiedLinkError failure) { loaded=false; }
        GPU_PROBE_AVAILABLE=loaded;
    }
    private static native String nativeGpuReport();
    private HandlerThread thread;
    private Messenger messenger;

    @Override public void onCreate() {
        super.onCreate();
        PostlainLogger.initialize(this);
        thread=new HandlerThread("POSTLAIN-Runtime-Process");
        thread.start();
        messenger=new Messenger(new Handler(thread.getLooper(),this::dispatch));
        PostlainLogger.info("runtime","HOST_BOOT","process pid="+Process.myPid());
    }

    @Override public IBinder onBind(Intent intent) {
        return messenger.getBinder();
    }

    private boolean dispatch(Message request) {
        if(request.what!=RuntimeHostProtocol.PREPARE)return true;
        Bundle data=request.getData();
        Bundle result=new Bundle();
        result.putInt(RuntimeHostProtocol.EXTRA_VERSION,RuntimeHostProtocol.VERSION);
        String status="INVALID_REQUEST", summary="Missing or unsupported runtime request.";
        String trace=data==null?"":data.getString(RuntimeHostProtocol.EXTRA_TRACE,"");
        String type=data==null?"":data.getString(RuntimeHostProtocol.EXTRA_GAME_TYPE,"");
        String folder=data==null?"":data.getString(RuntimeHostProtocol.EXTRA_FOLDER,"");
        try {
            Uri uri=Uri.parse(folder);
            if(data!=null&&data.getInt(RuntimeHostProtocol.EXTRA_VERSION,-1)==RuntimeHostProtocol.VERSION
                &&RuntimeHostProtocol.acceptedGameType(type)
                &&RuntimeHostFolderAccess.allowed(uri)
                &&trace.matches("[a-fA-F0-9-]{36}")) {
                GameDataPreflight.Report check=GameDataPreflight.examine(this,uri,type);
                boolean personalReady=RuntimePersonalImporter.imported(this);
                status=!check.complete?"GAME_DATA_INCOMPLETE":
                    personalReady?"PERSONAL_NATIVE_BOOTSTRAP_READY":"DATA_READY_EXECUTABLE_MISSING";
                String gpuStatus="Stock Vulkan in isolated runtime: UNVERIFIED";
                if(GPU_PROBE_AVAILABLE) {
                    try {
                        String nativeReport=nativeGpuReport();
                        PostlainLogger.captureReport("gpu","RUNTIME_HOST_GPU",nativeReport);
                        boolean instance=nativeReport!=null&&
                            nativeReport.contains("vkCreateInstance: 0");
                        boolean gpu=nativeReport!=null&&nativeReport.contains("GPU: ");
                        gpuStatus="Stock Vulkan instance: "+(instance?"PASS":"NOT VERIFIED")+
                            " · GPU enumerated: "+(gpu?"YES":"NO");
                    }catch(Throwable gpuFailure) {
                        gpuStatus="Stock Vulkan runtime probe failed: "+
                            gpuFailure.getClass().getSimpleName();
                        PostlainLogger.error("gpu","RUNTIME_GPU_PROBE_FAILED",gpuFailure);
                    }
                }else{
                    PostlainLogger.warn("gpu","RUNTIME_GPU_LIBRARY","JNI probe unavailable");
                }
                summary="POSTLAIN isolated runtime host is responsive.\n"+
                    "Process: "+Process.myPid()+"\n"+
                    check.summary+"\n"+
                    (personalReady?
                        "GTA V native backend: PERSONAL IMPORT READY (UNVERIFIED)\n":
                        "GTA V native backend: NOT IMPORTED\n")+
                    gpuStatus+"\n"+
                    "Driver gameplay qualification: NOT VERIFIED";
            }
        }catch(RuntimeException failure){
            status="PREFLIGHT_FAILED";
            summary="Runtime host preflight: "+failure.getClass().getSimpleName();
            PostlainLogger.error("runtime","HOST_PREFLIGHT_FAILED",failure);
        }
        result.putString(RuntimeHostProtocol.EXTRA_STATUS,status);
        result.putString(RuntimeHostProtocol.EXTRA_SUMMARY,summary);
        PostlainLogger.info("runtime","HOST_REPLY","trace="+trace+" status="+status);
        if(request.replyTo!=null){
            Message answer=Message.obtain(null,RuntimeHostProtocol.RESULT);
            answer.setData(result);
            try {request.replyTo.send(answer);}
            catch(RemoteException failure){
                PostlainLogger.error("runtime","HOST_REPLY_FAILED",failure);
            }
        }
        return true;
    }

    @Override public void onDestroy() {
        PostlainLogger.info("runtime","HOST_STOP","Runtime host process stopping");
        if(thread!=null)thread.quitSafely();
        super.onDestroy();
    }
}
