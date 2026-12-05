package com.postlain.launcher;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;
import android.view.Choreographer;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.Surface;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.FrameLayout;
import android.widget.TextView;

/** OS host only. Native POSTLAIN Composition paints the Surface via ANativeWindow. */
public final class PostlainActivity extends Activity
        implements SurfaceHolder.Callback, Choreographer.FrameCallback {
    private static final String TAG = "POSTLAIN-Product";
    private static final boolean NATIVE_LOADED;
    private static final String LOAD_ERROR;
    static {
        boolean loaded = false;
        String error = "";
        try {
            System.loadLibrary("postlain_product_android");
            loaded = true;
        } catch (UnsatisfiedLinkError ex) {
            error = String.valueOf(ex.getMessage());
            Log.e(TAG, "Native library load failed", ex);
        }
        NATIVE_LOADED = loaded;
        LOAD_ERROR = error;
    }

    private native long nativeCreate(int width, int height, boolean firstRun, int[] error);
    private native int nativeFont(long handle, byte[] atlas);
    private native int nativeSurface(long handle, Surface surface, int width, int height, long generation);
    private native int nativeSurfaceLost(long handle);
    private native int nativeFrame(long handle, long nowNanos);
    private native int nativeKey(long handle, int code, int action, long nowNanos);
    private native int nativeTouch(long handle, int action, float x, float y, long nowNanos);
    private native boolean nativeNeedsOnboarding(long handle);
    private native int nativeForeground(long handle);
    private native int nativeBackground(long handle);
    private native int nativeDestroy(long handle);

    private SurfaceView surface;
    private TextView errorPanel;
    private long nativeHandle;
    private long generation;
    private int surfaceWidth, surfaceHeight, renderWidth, renderHeight;
    private boolean attached, resumed, frameScheduled, nativeStartRequested;
    private static final String BOOT_MARKER = "native_boot_marker";

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController controller = getWindow().getInsetsController();
            if (controller != null) {
                controller.hide(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
                controller.setSystemBarsBehavior(
                        WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            }
        }
        FrameLayout root = new FrameLayout(this);
        surface = new SurfaceView(this);
        surface.getHolder().addCallback(this);
        surface.setFocusable(true);
        surface.requestFocus();
        root.addView(surface, new FrameLayout.LayoutParams(-1, -1));
        errorPanel = new TextView(this);
        errorPanel.setTextColor(Color.WHITE);
        errorPanel.setBackgroundColor(0xE0222433);
        errorPanel.setTextIsSelectable(true);
        errorPanel.setPadding(24, 24, 24, 24);
        errorPanel.setVisibility(View.GONE);
        root.addView(errorPanel, new FrameLayout.LayoutParams(-1, -2));
        setContentView(root);
        surface.setOnTouchListener((v, event) -> {
            if (!attached || nativeHandle == 0) return false;
            int action = event.getActionMasked();
            if (action != MotionEvent.ACTION_DOWN &&
                action != MotionEvent.ACTION_UP &&
                action != MotionEvent.ACTION_MOVE) return false;
            float x = event.getX() * renderWidth / Math.max(1f, surfaceWidth);
            float y = event.getY() * renderHeight / Math.max(1f, surfaceHeight);
            int status = nativeTouch(nativeHandle, action, x, y,
                                     event.getEventTime() * 1000000L);
            if (status != 0) failure("touch", status);
            else persistOnboardingIfFinished();
            return true;
        });
        String previousBoot = getPreferences(MODE_PRIVATE).getString(BOOT_MARKER, "");
        if (!previousBoot.isEmpty()) {
            failureText("Recovered after native process failure at: " + previousBoot +
                    "\nNative startup is disabled for this launch so POSTLAIN stays open.");
            return;
        }
        if (!NATIVE_LOADED) {
            failureText("Native library could not load: " + LOAD_ERROR);
            return;
        }
        nativeStartRequested = true;
    }

    /** Draw a small local ASCII bitmap atlas for the native text compositor. */
    private static byte[] createFont() {
        final int cellW = 12, cellH = 20, cols = 16, rows = 6;
        Bitmap bitmap = Bitmap.createBitmap(cellW * cols, cellH * rows,
                                             Bitmap.Config.ARGB_8888);
        try {
            Canvas canvas = new Canvas(bitmap);
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
            paint.setTypeface(Typeface.MONOSPACE);
            paint.setTextSize(16f);
            paint.setColor(Color.WHITE);
            for (int code = 32; code < 128; ++code) {
                int index = code - 32;
                float x = (index % cols) * cellW + 1f;
                float y = (index / cols) * cellH + 16f;
                canvas.drawText(String.valueOf((char) code), x, y, paint);
            }
            int width = bitmap.getWidth(), height = bitmap.getHeight();
            int[] pixels = new int[width * height];
            byte[] alpha = new byte[pixels.length];
            bitmap.getPixels(pixels, 0, width, 0, 0, width, height);
            for (int i = 0; i < pixels.length; ++i)
                alpha[i] = (byte) (pixels[i] >>> 24);
            return alpha;
        } finally {
            bitmap.recycle();
        }
    }

    private void failureText(String detail) {
        Log.e(TAG, detail);
        errorPanel.setVisibility(View.VISIBLE);
        errorPanel.setText("POSTLAIN Developer Preview\nStartup/runtime error\n" + detail
                + "\n\nThe app remains open to display this diagnostic.");
    }
    private void failure(String stage, int status) {
        stopFrames();
        failureText(stage + " failed: native status " + status);
    }
    private void persistOnboardingIfFinished() {
        if (nativeHandle != 0 && !nativeNeedsOnboarding(nativeHandle) &&
            getPreferences(MODE_PRIVATE).getBoolean("first_run", true)) {
            getPreferences(MODE_PRIVATE).edit().putBoolean("first_run", false).apply();
        }
    }

    private void scheduleFrame() {
        if (resumed && attached && !frameScheduled) {
            frameScheduled = true;
            Choreographer.getInstance().postFrameCallback(this);
        }
    }
    private void stopFrames() {
        if (frameScheduled) Choreographer.getInstance().removeFrameCallback(this);
        frameScheduled = false;
    }
    @Override public void surfaceCreated(SurfaceHolder holder) {
        // Android calls surfaceChanged with the first valid dimensions next.
        // Do not attach twice or initialize against a zero-sized Surface.
    }
    @Override public void surfaceChanged(SurfaceHolder holder, int format,
                                          int width, int height) {
        if (!NATIVE_LOADED || !nativeStartRequested || width <= 0 || height <= 0) return;
        if (attached && width == surfaceWidth && height == surfaceHeight) return;
        stopFrames();
        disposeNative();
        surfaceWidth = width;
        surfaceHeight = height;
        double scale = Math.min(1.0, Math.min(1280.0 / width, 720.0 / height));
        renderWidth = Math.max(1, (int) Math.round(width * scale));
        renderHeight = Math.max(1, (int) Math.round(height * scale));
        boolean first = getPreferences(MODE_PRIVATE).getBoolean("first_run", true);
        int[] error = new int[2];
        getPreferences(MODE_PRIVATE).edit().putString(BOOT_MARKER, "nativeCreate").commit();
        nativeHandle = nativeCreate(renderWidth, renderHeight, first, error);
        if (nativeHandle == 0) {
            failureText("bootstrap failed at stage " + error[0] +
                    ", status " + error[1]);
            return;
        }
        getPreferences(MODE_PRIVATE).edit().putString(BOOT_MARKER, "nativeFont").commit();
        try {
            int fontStatus = nativeFont(nativeHandle, createFont());
            if (fontStatus != 0) Log.w(TAG, "Font atlas rejected: " + fontStatus);
        } catch (RuntimeException | OutOfMemoryError e) {
            Log.e(TAG, "Text atlas unavailable", e);
        }
        getPreferences(MODE_PRIVATE).edit().putString(BOOT_MARKER, "nativeSurface").commit();
        int status = nativeSurface(nativeHandle, holder.getSurface(),
                                   renderWidth, renderHeight, ++generation);
        if (status != 0) {
            failure("attach Surface", status);
            return;
        }
        attached = true;
        if (resumed) {
            getPreferences(MODE_PRIVATE).edit().putString(BOOT_MARKER, "nativeForeground").commit();
            status = nativeForeground(nativeHandle);
            if (status != 0) { failure("foreground", status); return; }
        }
        getPreferences(MODE_PRIVATE).edit().remove(BOOT_MARKER).commit();
        errorPanel.setVisibility(View.GONE);
        scheduleFrame();
    }
    @Override public void surfaceDestroyed(SurfaceHolder holder) {
        stopFrames();
        if (attached && nativeHandle != 0) {
            int status = nativeSurfaceLost(nativeHandle);
            if (status != 0) failureText("detach Surface failed: " + status);
        }
        attached = false;
    }
    @Override public void doFrame(long frameTimeNanos) {
        frameScheduled = false;
        if (!resumed || !attached || nativeHandle == 0) return;
        getPreferences(MODE_PRIVATE).edit().putString(BOOT_MARKER, "nativeFrame").commit();
        int status = nativeFrame(nativeHandle, frameTimeNanos);
        if (status != 0) { failure("render/present", status); return; }
        getPreferences(MODE_PRIVATE).edit().remove(BOOT_MARKER).commit();
        scheduleFrame();
    }
    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        if (!attached || nativeHandle == 0) return super.dispatchKeyEvent(event);
        int action = event.getAction();
        if (action != KeyEvent.ACTION_DOWN && action != KeyEvent.ACTION_UP)
            return super.dispatchKeyEvent(event);
        int status = nativeKey(nativeHandle, event.getKeyCode(), action,
                               event.getEventTime() * 1000000L);
        if (status != 0) { failure("key", status); return true; }
        persistOnboardingIfFinished();
        return true;
    }
    @Override protected void onResume() {
        super.onResume();
        resumed = true;
        if (attached && nativeHandle != 0) {
            getPreferences(MODE_PRIVATE).edit().putString(BOOT_MARKER, "resumeForeground").commit();
            int status = nativeForeground(nativeHandle);
            if (status != 0) { failure("resume", status); return; }
            getPreferences(MODE_PRIVATE).edit().remove(BOOT_MARKER).commit();
        }
        scheduleFrame();
    }
    @Override protected void onPause() {
        resumed = false;
        stopFrames();
        if (nativeHandle != 0) {
            int status = nativeBackground(nativeHandle);
            if (status != 0) Log.w(TAG, "Background transition: " + status);
        }
        super.onPause();
    }
    private void disposeNative() {
        if (nativeHandle == 0) return;
        if (attached) {
            int status = nativeSurfaceLost(nativeHandle);
            if (status != 0) Log.e(TAG, "Surface teardown: " + status);
            attached = false;
        }
        int status = nativeDestroy(nativeHandle);
        if (status != 0) Log.e(TAG, "Native shutdown: " + status);
        nativeHandle = 0;
    }
    @Override protected void onDestroy() {
        stopFrames();
        disposeNative();
        super.onDestroy();
    }
}
