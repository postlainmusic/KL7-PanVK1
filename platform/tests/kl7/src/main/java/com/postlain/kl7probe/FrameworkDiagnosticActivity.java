package com.postlain.kl7probe;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import org.json.JSONObject;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Local-only native framework evidence, distinct from source-mapping checklists. */
public final class FrameworkDiagnosticActivity extends Activity {
    static { System.loadLibrary("frameworkdiagnostic"); }
    private native String runNative();
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private TextView view;
    private String lastReport = "";
    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(18, 18, 18, 18);
        TextView title = new TextView(this);
        title.setText("POSTLAIN FRAMEWORK v14 • KL7 native verification\n" +
            "Group 1: 18 domains / 111 source items; Group 2: 15 domains / 75 source items. " +
            "33 domain ABI mappings + 186 source checklist entries. Measured smoke cases are separate from acceptance.");
        root.addView(title);
        Button run = new Button(this);
        run.setText("RUN FRAMEWORK v14 • ALL DOMAIN ABI + BEHAVIOR");
        root.addView(run);
        Button copy = new Button(this);
        copy.setText("COPY FRAMEWORK JSON");
        root.addView(copy);
        Button export = new Button(this);
        export.setText("EXPORT FRAMEWORK JSON");
        root.addView(export);
        ScrollView scroll = new ScrollView(this);
        view = new TextView(this);
        view.setText("Local-only; no credentials, payments, network or special permissions.");
        view.setTextIsSelectable(true);
        scroll.addView(view);
        root.addView(scroll);
        setContentView(root);
        run.setOnClickListener(v -> {
            run.setEnabled(false);
            view.setText("Running real native Framework APIs...");
            executor.execute(() -> {
                String output;
                try { output = new JSONObject(runNative()).toString(2); }
                catch (Throwable error) {
                    output = "{\"error\":" + JSONObject.quote(
                        error.getClass().getSimpleName() + ": " + error.getMessage()) + "}";
                }
                final String report = output;
                runOnUiThread(() -> {
                    lastReport = report;
                    view.setText(report);
                    run.setEnabled(true);
                });
            });
        });
        copy.setOnClickListener(v -> {
            if (lastReport.isEmpty()) return;
            ClipboardManager manager = (ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
            if (manager != null) manager.setPrimaryClip(
                ClipData.newPlainText("POSTLAIN Framework KL7", lastReport));
        });
        export.setOnClickListener(v -> {
            if (lastReport.isEmpty()) return;
            Intent send = new Intent(Intent.ACTION_SEND);
            send.setType("application/json");
            send.putExtra(Intent.EXTRA_TEXT, lastReport);
            startActivity(Intent.createChooser(send,"Export Framework diagnostic"));
        });
    }
    @Override protected void onDestroy() {
        executor.shutdown();
        super.onDestroy();
    }
}
