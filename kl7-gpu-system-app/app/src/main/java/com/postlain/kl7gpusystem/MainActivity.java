package com.postlain.kl7gpusystem;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

public final class MainActivity extends Activity {
    static { System.loadLibrary("kl7probe"); }
    private native String nativeSystemReport();
    private native String nativePanvkReport(String nativeLibraryDir, String shaderPath);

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
        phase.setText("ROOTLESS NATIVE ENGINE  /  ALPHA 0.6");
        phase.setTextColor(Color.rgb(91, 190, 255));
        phase.setTextSize(11);
        phase.setPadding(0, 8, 0, 8);
        page.addView(phase);

        section(page, "01  ANDROID BASELINE", nativeSystemReport(), Color.rgb(91, 190, 255));
        String shader = installShaderAsset();
        String panvk = shader.isEmpty() ? "Compute shader asset missing" :
                nativePanvkReport(getApplicationInfo().nativeLibraryDir, shader);
        section(page, "02  PRIVATE PANVK RUNTIME", panvk, Color.rgb(91, 220, 170));

        TextView note = new TextView(this);
        note.setText("\nEXPERIMENTAL DEVICE BUILD\nThe app loads the bundled PanVK driver only inside its own process. It does not replace Android's system Vulkan driver or modify vendor/system partitions. Stock graphics remains the fallback.");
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
