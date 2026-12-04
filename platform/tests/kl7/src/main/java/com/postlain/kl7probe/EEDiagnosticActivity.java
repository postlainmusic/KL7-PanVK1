package com.postlain.kl7probe;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Color;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.Surface;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.widget.Button;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Manual, foreground-only EE device diagnostic. No network, root, private
 * filesystem access, automated upload, accessibility service or hidden work.
 * Native EE/Bridge/Composition handles are created/used/destroyed by ONE
 * background thread per run, matching their owner-thread C ABI contracts.
 * The Surface is borrowed during each synchronous benchmark only.
 */
public final class EEDiagnosticActivity extends Activity implements SurfaceHolder.Callback {
    static { System.loadLibrary("eediagnostic"); }
    private static final int CREATE_JSON = 55;
    private static final int COLOR_BG = Color.rgb(10, 13, 21);
    private static final int COLOR_TEXT = Color.rgb(235, 241, 251);
    private static final String[] MODES = {
        "RUN ALL 01–12", "01 Architecture", "02 Kernel", "03 Vulkan Bridge",
        "04 Rendering", "05 Scene", "06 Input & Focus", "07 Motion",
        "08 Visual", "09 Sonic & Haptic", "10 Adaptive",
        "11 SDK", "12 Qualification"
    };

    private native String runNative(Surface surface, int mode);
    private native void cancelNative();
    private native void queueNativeInput(int kind, int code, int action,
                                        float x, float y, long timestampNs);

    private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "POSTLAIN-EE-Owner");
        t.setPriority(Thread.NORM_PRIORITY);
        return t;
    });
    private final AtomicBoolean running = new AtomicBoolean(false);
    private volatile boolean surfaceReady;
    private volatile boolean foreground;
    private SurfaceView surfaceView;
    private TextView status, reportView;
    private Button cancelButton;
    private String reportJson;

    private int dp(int value) {
        return Math.round(getResources().getDisplayMetrics().density * value);
    }
    private TextView label(String value, int size) {
        TextView v = new TextView(this);
        v.setText(value);
        v.setTextSize(size);
        v.setTextColor(COLOR_TEXT);
        v.setPadding(dp(10), dp(6), dp(10), dp(6));
        return v;
    }
    private Button button(String text, View.OnClickListener click) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setOnClickListener(click);
        return b;
    }
    private void progress(final String name, final String state) {
        runOnUiThread(() -> {
            if (!isFinishing() && status != null) {
                status.setText("EE • " + name + "\n" + state);
            }
        });
    }
    /** Called by the native benchmark owner thread; never blocks its render loop. */
    @SuppressWarnings("unused")
    private void onNativeProgress(String name, String state) {
        progress(name, state);
    }

    /**
     * Native caller invokes at workload boundaries, not every frame.
     * Indices: Android thermal severity, RAM available/threshold, saver,
     * battery level %, current uA, voltage mV, low-memory, monotonic sample.
     * UNKNOWN is -1, not a made-up measurement.
     */
    @SuppressWarnings("unused")
    private long[] readDeviceSample() {
        long[] o = {-1,-1,-1,-1,-1,-1,-1,-1,System.nanoTime()};
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                PowerManager pm = (PowerManager)getSystemService(POWER_SERVICE);
                if (pm != null) {
                    o[0] = pm.getCurrentThermalStatus();
                    o[3] = pm.isPowerSaveMode() ? 1 : 0;
                }
            }
        } catch (RuntimeException ignored) {}
        try {
            ActivityManager am = (ActivityManager)getSystemService(ACTIVITY_SERVICE);
            if (am != null) {
                ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
                am.getMemoryInfo(mi);
                o[1] = mi.availMem;
                o[2] = mi.threshold;
                o[7] = mi.lowMemory ? 1 : 0;
            }
        } catch (RuntimeException ignored) {}
        try {
            BatteryManager bm = (BatteryManager)getSystemService(BATTERY_SERVICE);
            if (bm != null) {
                int current = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW);
                if (current != Integer.MIN_VALUE) o[5] = current;
            }
            Intent battery = registerReceiver(null,
                new android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (battery != null) {
                int level = battery.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                int scale = battery.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
                if (level >= 0 && scale > 0) o[4] = 100L * level / scale;
                int voltage = battery.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1);
                if (voltage > 0) o[6] = voltage;
            }
        } catch (RuntimeException ignored) {}
        return o;
    }

    /** Permission VIBRATE is an ordinary Android permission, not root. */
    @SuppressWarnings("unused")
    private void emitHaptic(int effect, int durationMs, int strengthPermille) {
        if (!foreground || strengthPermille <= 0 || durationMs <= 0) return;
        try {
            Vibrator v = (Vibrator)getSystemService(VIBRATOR_SERVICE);
            if (v != null && v.hasVibrator() && Build.VERSION.SDK_INT >= 26) {
                int amplitude = Math.min(255, Math.max(1, strengthPermille * 255 / 1000));
                v.vibrate(VibrationEffect.createOneShot(
                    Math.min(120, durationMs), amplitude));
            }
        } catch (RuntimeException ignored) {}
    }
    private boolean readyToRun() {
        return foreground && surfaceReady && surfaceView != null &&
            surfaceView.getHolder().getSurface() != null &&
            surfaceView.getHolder().getSurface().isValid();
    }
    private void start(int mode) {
        if (!readyToRun()) {
            status.setText("Surface chưa sẵn sàng hoặc app không foreground.");
            return;
        }
        if (!running.compareAndSet(false, true)) return;
        reportJson = null;
        status.setText("EE • " + MODES[mode] + "\nĐang đo trên thiết bị...");
        reportView.setText("Đang chạy. Có thể bấm Cancel. Không rời app khi đo Vulkan.");
        cancelButton.setEnabled(true);
        surfaceView.setKeepScreenOn(true);
        final Surface selected = surfaceView.getHolder().getSurface();
        worker.execute(() -> {
            String result;
            try {
                result = runNative(selected, mode);
                if (result == null || result.length() == 0)
                    result = "{\"error\":\"Native diagnostic returned empty report\"}";
            } catch (Throwable e) {
                result = "{\"error\":" + JSONObject.quote(
                    e.getClass().getSimpleName() + ": " + e.getMessage()) + "}";
            }
            final String output = result;
            runOnUiThread(() -> {
                running.set(false);
                surfaceView.setKeepScreenOn(false);
                cancelButton.setEnabled(false);
                reportJson = output;
                try {
                    reportView.setText(new JSONObject(output).toString(2));
                } catch (JSONException ignored) {
                    reportView.setText(output);
                }
                status.setText("EE • " + MODES[mode] +
                    "\nĐã hoàn tất tác vụ. Xem phần FAIL / NOT_MEASURED trong JSON.");
            });
        });
    }
    @Override public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(COLOR_BG);
        getWindow().setNavigationBarColor(COLOR_BG);
        LinearLayout root = new LinearLayout(this);
        root.setBackgroundColor(COLOR_BG);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(8), dp(4), dp(8), dp(4));

        TextView header = label("POSTLAIN  •  EXPERIENCE ENGINE LAB", 17);
        root.addView(header);
        status = label("Chạy trực tiếp trên máy. Dữ liệu chỉ lưu trong app.", 12);
        root.addView(status);
        surfaceView = new SurfaceView(this);
        surfaceView.setBackgroundColor(Color.BLACK);
        surfaceView.getHolder().setFixedSize(640, 360);
        surfaceView.getHolder().addCallback(this);
        root.addView(surfaceView, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(190)));
        surfaceView.setFocusable(true);
        surfaceView.setFocusableInTouchMode(true);
        surfaceView.setOnTouchListener((view, event) -> {
            if (running.get()) {
                int action = event.getActionMasked();
                int mapped = action == MotionEvent.ACTION_UP ? 2 :
                    action == MotionEvent.ACTION_MOVE ? 3 : 1;
                float x = event.getX() * 640f / Math.max(1, view.getWidth());
                float y = event.getY() * 360f / Math.max(1, view.getHeight());
                queueNativeInput(2, action, mapped, x, y, System.nanoTime());
            }
            return true;
        });
        HorizontalScrollView modes = new HorizontalScrollView(this);
        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < MODES.length; ++i) {
            final int selected = i;
            buttons.addView(button(MODES[i], v -> start(selected)));
        }
        modes.addView(buttons);
        root.addView(modes);

        LinearLayout controls = new LinearLayout(this);
        controls.setOrientation(LinearLayout.HORIZONTAL);
        cancelButton = button("Cancel", v -> {
            cancelNative();
            status.setText("Đã yêu cầu dừng. Đang đóng tài nguyên an toàn.");
        });
        cancelButton.setEnabled(false);
        controls.addView(cancelButton, new LinearLayout.LayoutParams(0, dp(48), 1));
        controls.addView(button("Copy JSON", v -> {
            if (reportJson == null) return;
            ClipboardManager c = (ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
            if (c != null) c.setPrimaryClip(
                ClipData.newPlainText("POSTLAIN EE measured report", reportJson));
        }), new LinearLayout.LayoutParams(0, dp(48), 1));
        controls.addView(button("Export JSON", v -> {
            if (reportJson == null) return;
            Intent save = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            save.addCategory(Intent.CATEGORY_OPENABLE);
            save.setType("application/json");
            save.putExtra(Intent.EXTRA_TITLE,
                "postlain-ee-kl7-" + System.currentTimeMillis() + ".json");
            startActivityForResult(save, CREATE_JSON);
        }), new LinearLayout.LayoutParams(0, dp(48), 1));
        controls.addView(button("Share", v -> {
            if (reportJson == null) return;
            Intent share = new Intent(Intent.ACTION_SEND);
            share.setType("application/json");
            share.putExtra(Intent.EXTRA_TEXT, reportJson);
            startActivity(Intent.createChooser(share, "Share EE diagnostic"));
        }), new LinearLayout.LayoutParams(0, dp(48), 1));
        root.addView(controls);
        TextView legend = label(
            "P50/P95/P99: real wall time • GPU: Vulkan present, không đồng nghĩa GPU shader FPS\n" +
            "Thermal: Android severity, battery W: công suất điện tại đầu pin, KHÔNG phải GPU W",
            11);
        root.addView(legend);
        ScrollView scroller = new ScrollView(this);
        reportView = label("Run All hoặc chọn 01–12. Chạm khu vực render khi đo Input để ghi nhận input thật.", 12);
        reportView.setTextIsSelectable(true);
        scroller.addView(reportView);
        root.addView(scroller, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1));
        setContentView(root);
    }
    @Override public boolean onGenericMotionEvent(MotionEvent event) {
        if (running.get() && (event.getSource() & InputDevice.SOURCE_JOYSTICK)
                == InputDevice.SOURCE_JOYSTICK &&
                event.getActionMasked() == MotionEvent.ACTION_MOVE) {
            float x = event.getAxisValue(MotionEvent.AXIS_X);
            float y = event.getAxisValue(MotionEvent.AXIS_Y);
            queueNativeInput(3, 2, 3, x, y, System.nanoTime());
            return true;
        }
        return super.onGenericMotionEvent(event);
    }
    @Override public boolean onKeyDown(int keyCode, KeyEvent e) {
        if (running.get() && e.getRepeatCount() == 0)
            queueNativeInput(1, keyCode, 1, 0, 0, System.nanoTime());
        return super.onKeyDown(keyCode, e);
    }
    @Override public boolean onKeyUp(int keyCode, KeyEvent e) {
        if (running.get()) queueNativeInput(1, keyCode, 2, 0, 0, System.nanoTime());
        return super.onKeyUp(keyCode, e);
    }
    @Override public void surfaceCreated(SurfaceHolder holder) { surfaceReady = true; }
    @Override public void surfaceChanged(SurfaceHolder holder, int format, int w, int h) { surfaceReady = true; }
    @Override public void surfaceDestroyed(SurfaceHolder holder) {
        surfaceReady = false;
        if (running.get()) cancelNative();
    }
    @Override protected void onResume() { super.onResume(); foreground = true; }
    @Override protected void onPause() {
        foreground = false;
        if (running.get()) cancelNative();
        super.onPause();
    }
    @Override protected void onDestroy() {
        if (running.get()) cancelNative();
        worker.shutdown();
        super.onDestroy();
    }
    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != CREATE_JSON || result != RESULT_OK ||
            data == null || data.getData() == null || reportJson == null) return;
        Uri uri = data.getData();
        try (OutputStream stream = getContentResolver().openOutputStream(uri)) {
            if (stream == null) throw new java.io.IOException("No document output stream");
            stream.write(reportJson.getBytes(StandardCharsets.UTF_8));
            status.setText("Đã xuất JSON: " + uri);
        } catch (Exception e) {
            status.setText("Xuất JSON thất bại: " + e.getMessage());
        }
    }
}
