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
                &&"content".equalsIgnoreCase(uri.getScheme())
                &&trace.matches("[a-fA-F0-9-]{36}")) {
                GameDataPreflight.Report check=GameDataPreflight.examine(this,uri,type);
                status=check.complete?"DATA_READY_EXECUTABLE_MISSING":"GAME_DATA_INCOMPLETE";
                summary="POSTLAIN isolated runtime host is responsive.\n"+
                    "Process: "+Process.myPid()+"\n"+
                    check.summary+"\n"+
                    "GTA V executable backend: NOT INTEGRATED\n"+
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
