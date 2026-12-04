package com.postlain.kl7probe;
import android.app.Activity;
import android.os.Bundle;
import android.widget.*;
import android.content.*;
public class MainActivity extends Activity {
 static { System.loadLibrary("kl7probe"); }
 static native String probe();
 public void onCreate(Bundle b){super.onCreate(b); LinearLayout l=new LinearLayout(this);l.setOrientation(1);l.setPadding(24,24,24,24);Button run=new Button(this);run.setText("Run native diagnostics");Button copy=new Button(this);copy.setText("Copy report");TextView t=new TextView(this);t.setTextIsSelectable(true);ScrollView scroll=new ScrollView(this);scroll.addView(t);l.addView(run);l.addView(copy);l.addView(scroll);setContentView(l);run.setOnClickListener(v->{run.setEnabled(false);t.setText("Running...");new Thread(()->{String result=android.os.Build.MODEL+"\n"+probe();runOnUiThread(()->{t.setText(result);run.setEnabled(true);});}).start();});copy.setOnClickListener(v->((android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("POSTLAIN report",t.getText())));}
}
