package com.postlain.runtime;

import android.app.ActivityManager;
import android.content.ComponentCallbacks2;
import android.content.Context;
import android.content.res.Configuration;
import android.os.Build;
import android.os.PowerManager;

/**
 * Explicitly owned, public-SDK, event-driven Android observation adapter.
 * No thread, timer, polling, service, permission, or native singleton.
 * The host is responsible for start/close and forwarding sink observations to
 * its own Platform Runtime session. Never infer device power or GPU clocks.
 */
@SuppressWarnings("deprecation")
public final class PostlainAndroidEventGateway implements ComponentCallbacks2, AutoCloseable {
    public interface Sink {
        void onEnvironment(int knownMask,int thermalStatus,int memoryLow,
                           int powerSaver,long monotonicNs);
        void onLifecycle(int eventKind,long monotonicNs);
    }
    private final Context context;
    private final Sink sink;
    private final PowerManager power;
    private final ActivityManager activity;
    private PowerManager.OnThermalStatusChangedListener thermalListener;
    private boolean running;

    public PostlainAndroidEventGateway(Context context,Sink sink) {
        if(context==null || sink==null)throw new IllegalArgumentException("context/sink");
        this.context=context.getApplicationContext();
        this.sink=sink;
        power=(PowerManager)this.context.getSystemService(Context.POWER_SERVICE);
        activity=(ActivityManager)this.context.getSystemService(Context.ACTIVITY_SERVICE);
    }

    public synchronized void start() {
        if(running)return;
        running=true;
        context.registerComponentCallbacks(this);
        if(Build.VERSION.SDK_INT>=29 && power!=null) {
            thermalListener=status->publish();
            try {power.addThermalStatusListener(thermalListener);}
            catch(RuntimeException ignored) {thermalListener=null;}
        }
        publish();
    }
    public synchronized void foreground() {
        if(!running)return;
        sink.onLifecycle(2,System.nanoTime()); /* PLU_EVENT_FOREGROUND */
        publish();
    }
    public synchronized void background() {
        if(running)sink.onLifecycle(3,System.nanoTime()); /* PLU_EVENT_BACKGROUND */
    }
    public synchronized void publish() {
        if(!running)return;
        int mask=0,thermal=0,low=0,saver=0;
        try {
            if(Build.VERSION.SDK_INT>=29 && power!=null) {
                int reported=power.getCurrentThermalStatus();
                if(reported>=0 && reported<=6) {
                    thermal=reported;mask|=1; /* PLP_ACTIVE_ENV_THERMAL */
                }
            }
        } catch(RuntimeException ignored) { }
        try {
            if(activity!=null) {
                ActivityManager.MemoryInfo info=new ActivityManager.MemoryInfo();
                activity.getMemoryInfo(info);
                if(info.totalMem>0 && info.threshold>0 &&
                   info.threshold<=info.totalMem && info.availMem>=0 &&
                   info.availMem<=info.totalMem) {
                    low=info.lowMemory?1:0;mask|=2;
                }
            }
        } catch(RuntimeException ignored) { }
        try {
            if(power!=null) {saver=power.isPowerSaveMode()?1:0;mask|=4;}
        } catch(RuntimeException ignored) { }
        sink.onEnvironment(mask,thermal,low,saver,System.nanoTime());
    }

    @Override public void onTrimMemory(int level) {publish();}
    @Override public void onLowMemory() {publish();}
    @Override public void onConfigurationChanged(Configuration ignored) {publish();}
    @Override public synchronized void close() {
        if(!running)return;
        running=false;
        if(Build.VERSION.SDK_INT>=29 && power!=null && thermalListener!=null) {
            try {power.removeThermalStatusListener(thermalListener);}
            catch(RuntimeException ignored) { }
            thermalListener=null;
        }
        context.unregisterComponentCallbacks(this);
    }
}
