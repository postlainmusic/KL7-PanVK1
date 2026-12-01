package com.postlain.kl7gpusystem;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Message;
import android.os.Messenger;
import android.os.RemoteException;
import java.util.UUID;
import java.util.function.Consumer;

/** Bounded IPC: a native process preflight cannot be mistaken for playable GTA. */
final class RuntimeHostClient {
    private RuntimeHostClient(){}

    static void prepare(ConsoleHost host,Uri folder,String type,Consumer<String> callback) {
        new Session(host,folder,type,callback).start();
    }

    private static final class Session implements ServiceConnection {
        final ConsoleHost host;
        final Uri folder;
        final String type;
        final Consumer<String> callback;
        final Handler handler=new Handler(Looper.getMainLooper());
        boolean bound;
        boolean finished;
        final Runnable timeout=()->finish("POSTLAIN runtime host timed out. See Logs/Runtime.");

        Session(ConsoleHost host,Uri folder,String type,Consumer<String> callback){
            this.host=host;this.folder=folder;this.type=type;this.callback=callback;
        }

        void start() {
            if(folder==null||!"content".equalsIgnoreCase(folder.getScheme())){
                finish("Select a GTA V folder using Android's SAF folder picker first.");
                return;
            }
            Intent intent=new Intent();
            intent.setClassName(host.getPackageName(),
                "com.postlain.kl7gpusystem.PostlainRuntimeService");
            try {
                bound=host.bindService(intent,this,Context.BIND_AUTO_CREATE);
                if(!bound){finish("Android could not bind the POSTLAIN runtime process.");return;}
                handler.postDelayed(timeout,12000);
            }catch(RuntimeException failure){
                PostlainLogger.error("runtime","IPC_BIND_FAILED",failure);
                finish("Runtime IPC bind failed: "+failure.getClass().getSimpleName());
            }
        }

        @Override public void onServiceConnected(ComponentName name,IBinder service) {
            if(finished)return;
            try {
                Messenger receiver=new Messenger(service);
                Messenger reply=new Messenger(new Handler(Looper.getMainLooper(),message->{
                    if(message.what!=RuntimeHostProtocol.RESULT)return true;
                    Bundle data=message.getData();
                    String status=data.getString(RuntimeHostProtocol.EXTRA_STATUS,"INVALID_REPLY");
                    String summary=data.getString(RuntimeHostProtocol.EXTRA_SUMMARY,"No runtime details.");
                    PostlainLogger.info("runtime","HOST_RECEIPT","status="+status);
                    finish(summary);
                    return true;
                }));
                Message request=Message.obtain(null,RuntimeHostProtocol.PREPARE);
                Bundle params=new Bundle();
                params.putInt(RuntimeHostProtocol.EXTRA_VERSION,RuntimeHostProtocol.VERSION);
                params.putString(RuntimeHostProtocol.EXTRA_GAME_TYPE,type);
                params.putString(RuntimeHostProtocol.EXTRA_FOLDER,folder.toString());
                params.putString(RuntimeHostProtocol.EXTRA_TRACE,UUID.randomUUID().toString());
                request.setData(params);
                request.replyTo=reply;
                receiver.send(request);
            }catch(RemoteException|RuntimeException failure){
                PostlainLogger.error("runtime","HOST_REQUEST_FAILED",failure);
                finish("POSTLAIN runtime process could not reply: "+
                    failure.getClass().getSimpleName());
            }
        }

        @Override public void onServiceDisconnected(ComponentName name) {
            finish("POSTLAIN runtime host disconnected; see Logs/Runtime.");
        }

        void finish(String message) {
            if(finished)return;
            finished=true;
            handler.removeCallbacks(timeout);
            if(bound){try{host.unbindService(this);}catch(RuntimeException ignored){}}
            if(!host.isFinishing()&&!host.isDestroyed())callback.accept(message);
        }
    }
}
