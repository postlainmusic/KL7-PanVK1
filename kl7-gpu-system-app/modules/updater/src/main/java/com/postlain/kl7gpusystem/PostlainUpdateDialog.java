package com.postlain.kl7gpusystem;

import android.app.Activity;
import android.app.Dialog;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import java.util.Locale;

/** Native console-styled OTA sheet. The Android OS installation consent screen is intentionally untouched. */
final class PostlainUpdateDialog {
 final Activity activity;
 final Dialog dialog;
 final TextView title,detail,status,primary,secondary;
 final ProgressBar bar;
 final float scale;
 private boolean locked=false;
 boolean isShowing(){return dialog.isShowing();}
 void dismiss(){if(dialog.isShowing())dialog.dismiss();}
 private PostlainUpdateDialog(Activity a,int current,int latest,String versionName,String changelog,boolean mandatory) {
  activity=a;
  DisplayMetrics m=a.getResources().getDisplayMetrics();
  scale=Math.min(m.widthPixels/1920f,m.heightPixels/1080f);
  dialog=new Dialog(a);
  dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
  FrameLayout outer=new FrameLayout(a);
  GradientDrawable background=new GradientDrawable(GradientDrawable.Orientation.TL_BR,
    new int[]{0xff182744,0xff101b34,0xff080f21});
  background.setCornerRadius(px(34));
  background.setStroke(Math.max(1,px(2)),0x8ca1bbec);
  outer.setBackground(background);
  outer.setClipToOutline(true);
  LinearLayout body=new LinearLayout(a);
  body.setOrientation(LinearLayout.VERTICAL);
  body.setPadding(px(78),px(56),px(78),px(56));
  outer.addView(body,new FrameLayout.LayoutParams(-1,-2));
  TextView eyebrow=label("POSTLAIN  /  SYSTEM UPDATE",28,0xffa4c5ff,true);
  eyebrow.setLetterSpacing(.20f);
  body.addView(eyebrow,new LinearLayout.LayoutParams(-1,px(48)));
  title=label("Update available",59,Color.WHITE,true);
  LinearLayout.LayoutParams tp=new LinearLayout.LayoutParams(-1,px(107));
  tp.topMargin=px(6);body.addView(title,tp);
  detail=label("Version "+versionName+(mandatory?"  ·  Important update":""),31,0xffbecae2,false);
  detail.setMaxLines(2);detail.setSingleLine(false);
  body.addView(detail,new LinearLayout.LayoutParams(-1,px(76)));
  View divider=new View(a);
  divider.setBackgroundColor(0x526b84bd);
  LinearLayout.LayoutParams sep=new LinearLayout.LayoutParams(-1,Math.max(1,px(2)));
  sep.topMargin=px(17);sep.bottomMargin=px(24);body.addView(divider,sep);
  TextView versions=label("CURRENT  "+current+"      •      NEW BUILD  "+latest,27,0xff9cafce,false);
  versions.setLetterSpacing(.08f);
  body.addView(versions,new LinearLayout.LayoutParams(-1,px(58)));
  status=label(changelog.isEmpty()?"New POSTLAIN Console version available":changelog,27,0xffa9c9ef,false);
  status.setSingleLine(false);status.setMaxLines(3);
  body.addView(status,new LinearLayout.LayoutParams(-1,px(77)));
  bar=new ProgressBar(a,null,android.R.attr.progressBarStyleHorizontal);
  bar.setProgressTintList(ColorStateList.valueOf(0xff93b9ff));
  bar.setProgressBackgroundTintList(ColorStateList.valueOf(0x52465a80));
  bar.setMax(100);bar.setProgress(0);
  bar.setVisibility(View.GONE);
  LinearLayout.LayoutParams pp=new LinearLayout.LayoutParams(-1,Math.max(px(9),3));
  pp.bottomMargin=px(18);body.addView(bar,pp);
  LinearLayout actions=new LinearLayout(a);actions.setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL);
  LinearLayout.LayoutParams ap=new LinearLayout.LayoutParams(-1,px(95));
  ap.topMargin=px(12);body.addView(actions,ap);
  secondary=action("LATER",false);primary=action("DOWNLOAD & INSTALL",true);
  actions.addView(secondary,new LinearLayout.LayoutParams(px(240),px(88)));
  LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(px(460),px(88));bp.leftMargin=px(23);
  actions.addView(primary,bp);
  secondary.setOnClickListener(v->dialog.dismiss());
  dialog.setContentView(outer);
  Window w=dialog.getWindow();
  if(w!=null) {
   w.setBackgroundDrawableResource(android.R.color.transparent);
   w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
   WindowManager.LayoutParams attrs=w.getAttributes();attrs.dimAmount=.80f;w.setAttributes(attrs);
  }
 }
 private int px(float n){return Math.max(1,Math.round(n*scale));}
 private TextView label(String text,int size,int color,boolean bold) {
  TextView v=new TextView(activity);v.setText(text);v.setTextColor(color);
  v.setTextSize(TypedValue.COMPLEX_UNIT_PX,px(size));
  v.setTypeface(Typeface.create(bold?"sans-serif-medium":"sans-serif-light",Typeface.NORMAL));
  v.setGravity(Gravity.CENTER_VERTICAL);v.setIncludeFontPadding(false);
  return v;
 }
 private TextView action(String name,boolean filled) {
  TextView v=label(name,30,Color.WHITE,true);
  v.setGravity(Gravity.CENTER);v.setFocusable(true);v.setClickable(true);
  v.setSingleLine(true);
  GradientDrawable g=new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
     filled?new int[]{0xff335b9b,0xff253e72}:new int[]{0x333d5479,0x33263452});
  g.setCornerRadius(px(46));g.setStroke(Math.max(1,px(2)),filled?0xffa6c8ff:0x77879ec4);
  v.setBackground(g);
  v.setOnFocusChangeListener((view,focused)->
     view.animate().scaleX(focused?1.045f:1f).scaleY(focused?1.045f:1f).setDuration(160).start());
  return v;
 }
 static PostlainUpdateDialog showAuto(Activity a,int current,int latest,String versionName,String changelog,boolean mandatory){
  if(a.isFinishing()||a.isDestroyed())return null;
  PostlainUpdateDialog ui=new PostlainUpdateDialog(a,current,latest,versionName,changelog,mandatory);
  ui.locked=true;
  ui.dialog.setCancelable(false);
  ui.dialog.setCanceledOnTouchOutside(false);
  ui.primary.setVisibility(View.GONE);ui.secondary.setVisibility(View.GONE);
  ui.setState("Preparing system update","Downloading and verifying POSTLAIN automatically…",true);
  ui.dialog.show();
  Window w=ui.dialog.getWindow();
  if(w!=null){
   w.setLayout(WindowManager.LayoutParams.MATCH_PARENT,WindowManager.LayoutParams.MATCH_PARENT);
   w.setBackgroundDrawableResource(android.R.color.black);
   w.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|
       View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY|View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
  }
  return ui;
 }
 static PostlainUpdateDialog show(Activity a,int current,int latest,String versionName,String changelog,boolean mandatory,java.util.function.Consumer<PostlainUpdateDialog> onDownload) {
  if(a.isFinishing()||a.isDestroyed())return null;
  PostlainUpdateDialog ui=new PostlainUpdateDialog(a,current,latest,versionName,changelog,mandatory);
  ui.primary.setOnClickListener(v->{
   ui.primary.setOnClickListener(null);ui.secondary.setText("CLOSE");
   ui.setState("Downloading update","Preparing secure download…",true);
   onDownload.accept(ui);
  });
  ui.dialog.show();
  Window w=ui.dialog.getWindow();
  if(w!=null){
   DisplayMetrics m=a.getResources().getDisplayMetrics();
   w.setLayout(Math.min(Math.round(m.widthPixels*.78f),ui.px(1380)),
     WindowManager.LayoutParams.WRAP_CONTENT);
   w.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN|
      View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
  }
  ui.primary.requestFocus();
  return ui;
 }
 void setState(String heading,String text,boolean showProgress) {
  if(activity.isDestroyed()||!dialog.isShowing())return;
  title.setText(heading);status.setText(text);bar.setVisibility(showProgress?View.VISIBLE:View.GONE);
 }
 void progress(long bytes,long total,double speed) {
  if(activity.isDestroyed()||!dialog.isShowing())return;
  String size=String.format(Locale.US,"%.1f MB",bytes/1048576d);
  String rate=String.format(Locale.US,"%.1f MB/s",speed/1048576d);
  String amount=total>0?size+" / "+String.format(Locale.US,"%.1f MB",total/1048576d):size;
  status.setText(amount+"   ·   "+rate);
  bar.setIndeterminate(total<=0);
  if(total>0)bar.setProgress((int)Math.min(100,bytes*100/total));
 }
 void verified() {
  setState("Verified & ready","✓  SHA-256 matched. Preparing Android installation…",true);
  bar.setIndeterminate(false);bar.setProgress(100);
 }
 void installing() {
  setState("Installing update","Confirm the installation in Android to finish securely.",false);
 }
 void error(String message,Runnable retry) {
  setState("Update interrupted",message,false);
  if(locked){
   locked=false;dialog.setCancelable(true);primary.setVisibility(View.VISIBLE);secondary.setVisibility(View.VISIBLE);
   secondary.setText("CLOSE");secondary.setOnClickListener(v->dialog.dismiss());
  }
  primary.setText("RETRY");primary.setOnClickListener(v->{
   primary.setOnClickListener(null);
   setState("Downloading update","Retrying secure download…",true);retry.run();
  });
 }
}
