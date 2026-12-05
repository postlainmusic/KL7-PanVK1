package com.postlain.kl7probe;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.AppOpsManager;
import android.app.NotificationManager;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.os.Process;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.view.Display;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import com.postlain.runtime.PostlainAndroidEventGateway;

/** Explicit foreground diagnostic only. No manifest permissions, network or background service. */
public final class MainActivity extends Activity {
    static { System.loadLibrary("kl7probe"); }

    private final Object eventLock=new Object();
    private long eventHandle;
    private int lastEventStatus;
    private PostlainAndroidEventGateway eventGateway;
    private native String nativeBatteryElectrical(int currentUa,int voltageMv);
    private native long nativeEventCreate();
    private native int nativeEventObserve(long handle,int mask,int thermal,int low,int saver,long nowNs);
    private native int nativeEventLifecycle(long handle,int kind,long nowNs);
    private native String nativeEventSnapshot(long handle);
    private native int nativeEventDestroy(long handle);

    private static final int BATTERY=1, THERMAL=2, MEMORY=4, DISPLAY=8;
    private static final int NOTIFICATIONS=16, OVERLAY=64, USAGE=128, MEMORY_STATE=256;

    private native String probe(int known, int batteryPermille, int thermalStatus,
        long memoryAvailable, long memoryTotal, int displayWidth, int displayHeight,
        int refreshMillihz, int notificationPermitted, int overlayPermitted, int usagePermitted,
        int memoryLow, long memoryThreshold, boolean powerSave,
        int batteryCurrentUa, int batteryVoltageMv, long observedAtNs, String cacheDirectory);

    static final class Observed {
        int known, batteryPermille, thermalStatus, displayWidth, displayHeight, refreshMillihz;
        int notifications, overlay, usage, memoryLow;
        int batteryCurrentUa=Integer.MIN_VALUE, batteryVoltageMv=-1;
        long memoryAvailable, memoryTotal, memoryThreshold, privateFreeBytes, observedAtNs;
        String cacheDirectory="";
        boolean powerSave;
        String os = "";
        String diagnostics = "";
    }

    private Observed collect() {
        Observed a = new Observed();
        a.observedAtNs=System.nanoTime();
        a.os = "Manufacturer: " + Build.MANUFACTURER + "\n"
             + "Model: " + Build.MODEL + "\n"
             + "Android API: " + Build.VERSION.SDK_INT + "\n"
             + "Hardware string: " + Build.HARDWARE + "\n"
             + "Supported ABIs: " + android.text.TextUtils.join(", ", Build.SUPPORTED_ABIS) + "\n";
        if (Build.VERSION.SDK_INT >= 31)
            a.os += "Reported SoC model: " + Build.SOC_MODEL + "\n";
        try {
            Intent battery = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (battery != null) {
                int level = battery.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                int scale = battery.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
                if (level >= 0 && scale > 0 && level <= scale) {
                    a.batteryPermille = (int)((1000L * level) / scale);
                    a.known |= BATTERY;
                }
                int plugged = battery.getIntExtra(BatteryManager.EXTRA_PLUGGED, -1);
                if (plugged >= 0) a.diagnostics += "Battery plugged flag: " + plugged + "\n";
                final int voltageMv=battery.getIntExtra(BatteryManager.EXTRA_VOLTAGE,-1);
                a.batteryVoltageMv=voltageMv;
                BatteryManager source=(BatteryManager)getSystemService(BATTERY_SERVICE);
                if(source!=null) {
                    int currentUa=source.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW);
                    a.batteryCurrentUa=currentUa;
                    a.diagnostics += "Battery electrical observation: "
                        + nativeBatteryElectrical(currentUa,voltageMv) + "\n";
                } else a.diagnostics += "Battery electrical observation: UNKNOWN\n";
            }
        } catch (RuntimeException e) { a.diagnostics += "Battery API: UNKNOWN\n"; }
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                PowerManager power = (PowerManager)getSystemService(POWER_SERVICE);
                if (power != null) {
                    int status = power.getCurrentThermalStatus();
                    if (status >= 0 && status <= 6) {
                        a.thermalStatus = status;
                        a.known |= THERMAL;
                    }
                    a.powerSave = power.isPowerSaveMode();
                    a.diagnostics += "Power-save mode: " + a.powerSave + "\n";
                }
            }
        } catch (RuntimeException e) { a.diagnostics += "Thermal API: UNKNOWN\n"; }
        try {
            ActivityManager manager = (ActivityManager)getSystemService(ACTIVITY_SERVICE);
            ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
            if (manager != null) {
                manager.getMemoryInfo(mi);
                if (mi.totalMem > 0 && mi.availMem >= 0 && mi.availMem <= mi.totalMem) {
                    a.memoryAvailable = mi.availMem;
                    a.memoryTotal = mi.totalMem;
                    a.known |= MEMORY;
                    if (mi.threshold > 0 && mi.threshold <= mi.totalMem) {
                        a.memoryThreshold = mi.threshold;
                        a.memoryLow = mi.lowMemory ? 1 : 0;
                        a.known |= MEMORY_STATE;
                    }
                }
                a.diagnostics += "OS low-memory flag: " + mi.lowMemory + "\n";
            }
        } catch (RuntimeException e) { a.diagnostics += "Memory API: UNKNOWN\n"; }
        try {
            Display display = getWindowManager().getDefaultDisplay();
            DisplayMetrics m = new DisplayMetrics();
            display.getRealMetrics(m);
            int mhz = Math.round(display.getRefreshRate() * 1000f);
            if (m.widthPixels > 0 && m.heightPixels > 0 && mhz > 0) {
                a.displayWidth = m.widthPixels;
                a.displayHeight = m.heightPixels;
                a.refreshMillihz = mhz;
                a.known |= DISPLAY;
                a.diagnostics += "Display density DPI: " + m.densityDpi + "\n";
            }
        } catch (RuntimeException e) { a.diagnostics += "Display API: UNKNOWN\n"; }
        try {
            NotificationManager nm = (NotificationManager)getSystemService(NOTIFICATION_SERVICE);
            if (nm != null) {
                a.notifications = nm.areNotificationsEnabled() ? 1 : 0;
                a.known |= NOTIFICATIONS;
            }
        } catch (RuntimeException e) { a.diagnostics += "Notifications: UNKNOWN\n"; }
        try {
            a.overlay = Settings.canDrawOverlays(this) ? 1 : 0;
            a.known |= OVERLAY;
        } catch (RuntimeException e) { a.diagnostics += "Overlay access: UNKNOWN\n"; }
        try {
            AppOpsManager ops = (AppOpsManager)getSystemService(APP_OPS_SERVICE);
            if (ops != null) {
                int mode = ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,
                    Process.myUid(), getPackageName());
                a.usage = mode == AppOpsManager.MODE_ALLOWED ? 1 : 0;
                a.known |= USAGE;
            }
        } catch (RuntimeException e) { a.diagnostics += "Usage access: UNKNOWN\n"; }
        try {
            a.privateFreeBytes = getFilesDir().getUsableSpace();
            a.cacheDirectory=getCacheDir().getAbsolutePath();
            a.diagnostics += "Free space for this app (bytes): " + a.privateFreeBytes + "\n";
        } catch (RuntimeException e) { a.diagnostics += "App storage: UNKNOWN\n"; }
        a.diagnostics += "No special permission requested or granted by this diagnostic.\n";
        return a;
    }

    /** One-shot safety observation at actual optional work boundary. */
    private long[] collectAdmission() {
        long[] v = new long[7]; // mask, thermal, lowMemory, saver, time, availableRAM, threshold
        v[4] = System.nanoTime();
        try {
            PowerManager pm=(PowerManager)getSystemService(POWER_SERVICE);
            if (pm!=null && Build.VERSION.SDK_INT>=29) {
                int status=pm.getCurrentThermalStatus();
                if(status>=0 && status<=6) {v[1]=status;v[0]|=1;}
                v[3]=pm.isPowerSaveMode()?1:0;v[0]|=4;
            }
        } catch (RuntimeException ignored) { }
        try {
            ActivityManager am=(ActivityManager)getSystemService(ACTIVITY_SERVICE);
            if(am!=null) {
                ActivityManager.MemoryInfo mi=new ActivityManager.MemoryInfo();
                am.getMemoryInfo(mi);
                if(mi.totalMem>0 && mi.threshold>0 && mi.threshold<=mi.totalMem) {
                    v[2]=mi.lowMemory?1:0;v[0]|=2;
                    if(mi.availMem>=0 && mi.availMem<=mi.totalMem) {
                        v[5]=mi.availMem;
                        v[6]=mi.threshold;
                    }
                }
            }
        } catch (RuntimeException ignored) { }
        return v;
    }

    private void connectEvents() {
        synchronized(eventLock) {eventHandle=nativeEventCreate();}
        if(eventHandle==0)return;
        eventGateway=new PostlainAndroidEventGateway(this,new PostlainAndroidEventGateway.Sink() {
            @Override public void onEnvironment(int mask,int thermal,int low,int saver,long atNs) {
                synchronized(eventLock) {
                    if(eventHandle!=0)lastEventStatus=nativeEventObserve(
                        eventHandle,mask,thermal,low,saver,atNs);
                }
            }
            @Override public void onLifecycle(int kind,long atNs) {
                synchronized(eventLock) {
                    if(eventHandle!=0)lastEventStatus=nativeEventLifecycle(eventHandle,kind,atNs);
                }
            }
        });
        eventGateway.start();
    }
    @Override protected void onResume() {
        super.onResume();
        if(eventGateway!=null)eventGateway.foreground();
    }
    @Override protected void onPause() {
        if(eventGateway!=null)eventGateway.background();
        super.onPause();
    }
    @Override protected void onDestroy() {
        if(eventGateway!=null) {eventGateway.close();eventGateway=null;}
        synchronized(eventLock) {
            if(eventHandle!=0) {
                nativeEventLifecycle(eventHandle,4,System.nanoTime());
                nativeEventDestroy(eventHandle);
                eventHandle=0;
            }
        }
        super.onDestroy();
    }

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(24, 24, 24, 24);
        Button run = new Button(this);
        run.setText("Run real device intelligence");
        Button copy = new Button(this);
        copy.setText("Copy full diagnostics");
        TextView text = new TextView(this);
        text.setTextIsSelectable(true);
        text.setText("Tap Run to sample KL7 on demand. No network, root or private data access.");
        ScrollView scroll = new ScrollView(this);
        scroll.addView(text);
        root.addView(run);
        Button eeLab = new Button(this);
        eeLab.setText("Experience Engine Lab • 12 stages / Run All / Export JSON");
        eeLab.setAllCaps(false);
        root.addView(eeLab);
        eeLab.setOnClickListener(v ->
            startActivity(new Intent(this, EEDiagnosticActivity.class)));
        root.addView(copy);
        Button frameworkLab = new Button(this);
        frameworkLab.setText("Framework Lab • Native Group 1 + Group 2 / JSON");
        frameworkLab.setAllCaps(false);
        root.addView(frameworkLab);
        frameworkLab.setOnClickListener(v ->
            startActivity(new Intent(this, FrameworkDiagnosticActivity.class)));
        root.addView(scroll);
        setContentView(root);
        connectEvents();
        run.setOnClickListener(v -> {
            run.setEnabled(false);
            text.setText("Collecting public Android observations and native benchmarks...");
            new Thread(() -> {
                String report;
                try {
                    Observed sample = collect();
                    report = sample.os + sample.diagnostics + "\n"
                        + probe(sample.known, sample.batteryPermille, sample.thermalStatus,
                          sample.memoryAvailable, sample.memoryTotal,
                          sample.displayWidth, sample.displayHeight, sample.refreshMillihz,
                          sample.notifications, sample.overlay, sample.usage,
                          sample.memoryLow, sample.memoryThreshold, sample.powerSave,
                          sample.batteryCurrentUa, sample.batteryVoltageMv,
                          sample.observedAtNs, sample.cacheDirectory);
                    synchronized(eventLock) {
                        report += "\n\nANDROID EVENT-DRIVEN INTEGRATION\n"
                            + (eventHandle!=0?nativeEventSnapshot(eventHandle):
                               "Native event session: NOT AVAILABLE");
                        report += "\nLast Java event delivery status: " + lastEventStatus;
                    }
                } catch (Throwable failure) {
                    report = "DIAGNOSTIC FAILURE: " + failure.getClass().getSimpleName()
                        + ": " + String.valueOf(failure.getMessage());
                }
                final String finalReport = report;
                runOnUiThread(() -> { text.setText(finalReport); run.setEnabled(true); });
            }, "PostlainOneShotProbe").start();
        });
        copy.setOnClickListener(v -> {
            ClipboardManager clipboard =
                (ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
            clipboard.setPrimaryClip(ClipData.newPlainText("POSTLAIN KL7 intelligence",
                text.getText().toString()));
        });
    }
}
