package com.postlain.framework;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.os.Build;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.Display;
import android.view.WindowManager;

import java.util.Locale;

/**
 * Owner-thread Android framework adapter. Public Android SDK only.
 * No root, accessibility-service abuse, daemon, private system API,
 * background wakeup, implicit network call or runtime permission request.
 * Host Activity remains owner of user consent and onActivityResult.
 */
public final class PostlainAndroidFramework {
    public interface Observer {
        void onLifecycle(int state, long monotonicNs);
        void onCapabilitiesChanged();
    }
    private final Context app;
    private final Observer observer;
    private boolean foreground;
    private long generation;

    public PostlainAndroidFramework(Context context, Observer observer) {
        if (context == null || observer == null) {
            throw new IllegalArgumentException("context/observer");
        }
        this.app = context.getApplicationContext();
        this.observer = observer;
    }

    public synchronized void foreground() {
        foreground = true;
        generation++;
        observer.onLifecycle(2, SystemClock.elapsedRealtimeNanos());
        observer.onCapabilitiesChanged();
    }
    public synchronized void background() {
        foreground = false;
        generation++;
        observer.onLifecycle(3, SystemClock.elapsedRealtimeNanos());
    }
    public synchronized long generation() { return generation; }
    public synchronized boolean isForeground() { return foreground; }

    public boolean hasPermission(String name) {
        if (name == null || name.isEmpty()) return false;
        return app.checkSelfPermission(name) == PackageManager.PERMISSION_GRANTED;
    }
    public boolean powerSaveEnabled() {
        PowerManager p = (PowerManager) app.getSystemService(Context.POWER_SERVICE);
        return p != null && p.isPowerSaveMode();
    }
    public int thermalSeverityOrUnknown() {
        if (Build.VERSION.SDK_INT < 29) return -1;
        PowerManager p = (PowerManager) app.getSystemService(Context.POWER_SERVICE);
        return p != null ? p.getCurrentThermalStatus() : -1;
    }
    public int sdkLevel() { return Build.VERSION.SDK_INT; }
    public long monotonicTimeNs() { return SystemClock.elapsedRealtimeNanos(); }
    public float density() { return app.getResources().getDisplayMetrics().density; }
    public int widthPixels() { return app.getResources().getDisplayMetrics().widthPixels; }
    public int heightPixels() { return app.getResources().getDisplayMetrics().heightPixels; }

    /** The Activity triggers the Android picker: no file paths or broad storage. */
    public static Intent openDocument(String mime) {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType(mime == null || mime.isEmpty() ? "*/*" : mime);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION |
                   Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        return i;
    }
    public static Intent createDocument(String mime, String filename) {
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType(mime == null || mime.isEmpty() ? "application/octet-stream" : mime);
        if (filename != null && !filename.isEmpty())
            i.putExtra(Intent.EXTRA_TITLE, filename);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION |
                   Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        return i;
    }
    public Intent launchExternalPackage(String packageName) {
        if (!foreground || packageName == null || packageName.isEmpty()) return null;
        Intent i = app.getPackageManager().getLaunchIntentForPackage(packageName);
        if (i == null) return null;
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return i; /* caller Activity chooses startActivity with user consent */
    }
    public Intent appSettings() {
        return new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            android.net.Uri.parse("package:" + app.getPackageName()));
    }
}
