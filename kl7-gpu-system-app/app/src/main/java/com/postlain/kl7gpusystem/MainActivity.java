package com.postlain.kl7gpusystem;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.os.Bundle;
import android.view.Surface;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

public final class MainActivity extends Activity {
    static { System.loadLibrary("kl7probe"); }
    private native String nativeSystemReport();
    private native String nativeStockSurfaceReport(String vertexShaderPath, String fragmentShaderPath, Surface surface);
    private native String nativePanvkReport(String nativeLibraryDir, String computeShaderPath,
                                           String vertexShaderPath, String fragmentShaderPath, Surface surface);

    private TextView stockStatus;
    private TextView panvkStatus;
    private SurfaceView gpuSurface;
    private String computeShaderPath = "";
    private String vertexShaderPath = "";
    private String fragmentShaderPath = "";
    private volatile boolean probeRunning = false;
    private volatile boolean probeStarted = false;

    private String installAsset(String asset, String fileName) {
        File target = new File(getFilesDir(), fileName);
        try (InputStream in = getAssets().open(asset);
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
        h.setPadding(0, dp(22), 0, dp(8));
        page.addView(h);

        TextView value = new TextView(this);
        value.setText(body);
        value.setTextColor(Color.rgb(220, 230, 242));
        value.setTextSize(12);
        value.setLineSpacing(dp(5), 1.0f);
        value.setTextIsSelectable(true);
        page.addView(value);
        return value;
    }

    private void runSurfaceProbe() {
        if (probeRunning || gpuSurface == null) return;
        Surface surface = gpuSurface.getHolder().getSurface();
        if (surface == null || !surface.isValid()) return;
        if (computeShaderPath.isEmpty() || vertexShaderPath.isEmpty() || fragmentShaderPath.isEmpty()) {
            if (panvkStatus != null) panvkStatus.setText("ERROR: one or more SPIR-V shader assets are missing.");
            return;
        }
        probeRunning = true;
        probeStarted = true;
        final String nativeLibraryDir = getApplicationInfo().nativeLibraryDir;
        new Thread(() -> {
            String stockReport;
            String panvkReport;
            try {
                stockReport = nativeStockSurfaceReport(vertexShaderPath, fragmentShaderPath, surface);
                panvkReport = nativePanvkReport(nativeLibraryDir, computeShaderPath,
                        vertexShaderPath, fragmentShaderPath, surface);
            } catch (Throwable error) {
                stockReport = "Stock Vulkan test aborted: " + error;
                panvkReport = "Private PanVK test aborted: " + error;
            }
            final String stock = stockReport;
            final String panvk = panvkReport;
            runOnUiThread(() -> {
                if (stockStatus != null) stockStatus.setText(stock);
                if (panvkStatus != null) panvkStatus.setText(panvk);
                probeRunning = false;
            });
        }, "KL7-GPU-Benchmark").start();
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(Color.rgb(8, 12, 20));
        getWindow().setNavigationBarColor(Color.rgb(8, 12, 20));

        computeShaderPath = installAsset("panvk_compute.comp.spv", "panvk_compute.comp.spv");
        vertexShaderPath = installAsset("kl7_scene.vert.spv", "kl7_scene.vert.spv");
        fragmentShaderPath = installAsset("kl7_scene.frag.spv", "kl7_scene.frag.spv");

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.rgb(8, 12, 20));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(dp(22), dp(18), dp(22), dp(8));
        TextView brand = new TextView(this);
        brand.setText("KL7 GPU SYSTEM");
        brand.setTextColor(Color.WHITE);
        brand.setTextSize(23);
        brand.setLetterSpacing(0.08f);
        header.addView(brand);
        TextView phase = new TextView(this);
        phase.setText("REAL-TIME 3D BENCHMARK  /  PRIVATE PANVK");
        phase.setTextColor(Color.rgb(91, 190, 255));
        phase.setTextSize(10);
        phase.setPadding(0, dp(6), 0, dp(4));
        header.addView(phase);
        root.addView(header);

        gpuSurface = new SurfaceView(this);
        gpuSurface.getHolder().setFormat(PixelFormat.RGBA_8888);
        LinearLayout.LayoutParams surfaceParams =
                new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(250));
        surfaceParams.setMargins(dp(12), dp(4), dp(12), dp(8));
        root.addView(gpuSurface, surfaceParams);
        gpuSurface.getHolder().addCallback(new SurfaceHolder.Callback() {
            @Override public void surfaceCreated(SurfaceHolder holder) { }

            @Override public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {
                if (!probeStarted) runSurfaceProbe();
            }

            @Override public void surfaceDestroyed(SurfaceHolder holder) {
                // Do not clear probeRunning: native code may still hold an ANativeWindow reference.
            }
        });

        Button runButton = new Button(this);
        runButton.setText("RUN GPU BENCHMARK");
        runButton.setOnClickListener(v -> {
            if (probeRunning) return;
            probeStarted = false;
            runSurfaceProbe();
        });
        root.addView(runButton, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(48)));

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout logs = new LinearLayout(this);
        logs.setOrientation(LinearLayout.VERTICAL);
        logs.setPadding(dp(22), 0, dp(22), dp(28));
        section(logs, "01  ANDROID BASELINE", nativeSystemReport(), Color.rgb(91, 190, 255));
        stockStatus = section(logs, "02  STOCK ANDROID VULKAN",
                "Waiting for Surface + 3D benchmark...", Color.rgb(91, 220, 170));
        panvkStatus = section(logs, "03  PRIVATE PANVK + 3D",
                "Waiting for Surface + private driver...", Color.rgb(91, 220, 170));
        TextView note = new TextView(this);
        note.setText("\nBENCHMARK NOTES\nThe scene is a procedural 3D forest valley rendered by a real Vulkan graphics pipeline with depth testing. Four load levels increase terrain geometry and instanced trees. Reported FPS includes acquire/present synchronization and may be limited by display refresh. GPU timestamp queries and isolated peak-throughput mode are future additions. PanVK remains app-private and does not replace Android's system Vulkan driver.");
        note.setTextColor(Color.rgb(145, 160, 180));
        note.setTextSize(11);
        note.setPadding(0, dp(24), 0, 0);
        logs.addView(note);
        scroll.addView(logs);
        root.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1.0f));
        setContentView(root);
    }
}
