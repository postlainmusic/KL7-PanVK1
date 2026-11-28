package com.postlain.kl7gpusystem;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

public final class MainActivity extends Activity {
    static { System.loadLibrary("kl7probe"); }
    private native String nativeSystemReport();

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().getDecorView().setSystemUiVisibility(0);
        getWindow().setStatusBarColor(Color.rgb(8, 12, 20));
        getWindow().setNavigationBarColor(Color.rgb(8, 12, 20));

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(28, 36, 28, 28);
        page.setBackgroundColor(Color.rgb(8, 12, 20));

        TextView brand = new TextView(this);
        brand.setText("KL7 GPU SYSTEM");
        brand.setTextColor(Color.WHITE);
        brand.setTextSize(25);
        brand.setLetterSpacing(0.08f);
        page.addView(brand);

        TextView phase = new TextView(this);
        phase.setText("ROOTLESS NATIVE ENGINE  /  ALPHA 0.1");
        phase.setTextColor(Color.rgb(91, 190, 255));
        phase.setTextSize(11);
        phase.setPadding(0, 8, 0, 28);
        page.addView(phase);

        TextView report = new TextView(this);
        report.setText(nativeSystemReport());
        report.setTextColor(Color.rgb(220, 230, 242));
        report.setTextSize(13);
        report.setLineSpacing(7, 1.0f);
        report.setTextIsSelectable(true);
        page.addView(report);

        TextView note = new TextView(this);
        note.setText("\nSTAGE 0: ANDROID-NATIVE BASELINE\nThis build checks the stock Android Vulkan path and Mali device-node permissions. It does not install or replace the system driver. Private PanVK runtime integration is the next stage.");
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
