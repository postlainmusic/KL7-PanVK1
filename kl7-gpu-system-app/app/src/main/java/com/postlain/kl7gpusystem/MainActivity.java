package com.postlain.kl7gpusystem;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.os.Bundle;
import android.view.Surface;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

public final class MainActivity extends Activity {
    static { System.loadLibrary("kl7probe"); }
    private native String nativeSystemReport();
    private native String nativeStockSurfaceReport(Surface surface);
    private native String nativePanvkReport(String nativeLibraryDir, String shaderPath, Surface surface);

    private TextView stockSurfaceStatus;
    private TextView panvkStatus;
    private String shaderPath = "";
    private boolean probeStarted = false;

    private String installShaderAsset() {
        File target = new File(getFilesDir(), "panvk_compute.comp.spv");
        try (InputStream in = getAssets().open("panvk_compute.comp.spv");
             FileOutputStream out = new FileOutputStream(target)) {
            byte[] buffer = new byte[8192];
            int n;
            while ((n = in.read(buffer)) > 0) out.write(buffer, 0, n);
            return target.getAbsolutePath();
        } catch (Exception e) {
            return "";
        }
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private TextView section(LinearLayout page, String heading, String body, int accent) {
        TextView h = new TextView(this);
        h.setText(heading);
        h.setTextColor(accent);
        h.setTextSize(12);
        h.setLetterSpacing(0.08f);
        h.setPadding(0, 26, 0, 8);
        page.addView(h);

        TextView value = new TextView(this);
        value.setText(body);
        value.setTextColor(Color.rgb(220, 230, 242));
        value.setTextSize(13);
        value.setLineSpacing(7, 1.0f);
        value.setTextIsSelectable(true);
        page.addView(value);
        return value;
    }

    private void runSurfaceProbe(Surface surface) {
        if (probeStarted || shaderPath.isEmpty() || surface == null || !surface.isValid()) return;
        probeStarted = true;
        final String nativeLibraryDir = getApplicationInfo().nativeLibraryDir;
        new Thread(() -> {
            String stockReport = nativeStockSurfaceReport(surface);
            String panvkReport = nativePanvkReport(nativeLibraryDir, shaderPath, surface);
            runOnUiThread(() -> {
                if (stockSurfaceStatus != null) stockSurfaceStatus.setText(stockReport);
                if (panvkStatus != null) panvkStatus.setText(panvkReport);
            });
        }, "KL7-PanVK-Probe").start();
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(Color.rgb(8, 12, 20));
        getWindow().setNavigationBarColor(Color.rgb(8, 12, 20));

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(28, 36, 28, 32);
        page.setBackgroundColor(Color.rgb(8, 12, 20));

        TextView brand = new TextView(this);
        brand.setText("KL7 GPU SYSTEM");
        brand.setTextColor(Color.WHITE);
        brand.setTextSize(25);
        brand.setLetterSpacing(0.08f);
        page.addView(brand);

        TextView phase = new TextView(this);
        phase.setText("ROOTLESS NATIVE ENGINE  /  ALPHA 0.8.2");
        phase.setTextColor(Color.rgb(91, 190, 255));
        phase.setTextSize(11);
        phase.setPadding(0, 8, 0, 8);
        page.addView(phase);

        SurfaceView gpuSurface = new SurfaceView(this);
        gpuSurface.getHolder().setFormat(PixelFormat.RGBA_8888);
        LinearLayout.LayoutParams surfaceParams =
                new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(180));
        surfaceParams.topMargin = dp(18);
        page.addView(gpuSurface, surfaceParams);
        gpuSurface.getHolder().addCallback(new SurfaceHolder.Callback() {
            @Override public void surfaceCreated(SurfaceHolder holder) { }

            @Override public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {
                runSurfaceProbe(holder.getSurface());
            }

            @Override public void surfaceDestroyed(SurfaceHolder holder) {
                probeStarted = false;
            }
        });

        section(page, "01  ANDROID BASELINE", nativeSystemReport(), Color.rgb(91, 190, 255));
        shaderPath = installShaderAsset();
        stockSurfaceStatus = section(page, "02  STOCK ANDROID VULKAN + SURFACE",
                "Waiting for Android Surface to become ready...",
                Color.rgb(91, 220, 170));
        panvkStatus = section(page, "03  PRIVATE PANVK + SURFACE PROBE",
                shaderPath.isEmpty() ? "Compute shader asset missing" :
                        "Waiting for Android Surface to become ready...",
                Color.rgb(91, 220, 170));

        TextView note = new TextView(this);
        note.setText("\nEXPERIMENTAL DEVICE BUILD\nPanVK runs only inside this app. Section 02 tests the stock Android Vulkan driver on a native Surface + swapchain. Section 03 separately tests private PanVK. The current present backend copies completed AHardwareBuffer pixels into ANativeWindow through CPU memory, so it is not zero-copy and does not replace Android's system driver.");
        note.setTextColor(Color.rgb(145, 160, 180));
        note.setTextSize(12);
        note.setPadding(0, 28, 0, 0);
        page.addView(note);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.addView(page);
        setContentView(scroll);
    }
}
