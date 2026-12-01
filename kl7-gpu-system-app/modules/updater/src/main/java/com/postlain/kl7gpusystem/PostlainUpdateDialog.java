package com.postlain.kl7gpusystem;

import android.app.Activity;
import android.app.Dialog;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.*;
import android.widget.*;
import java.util.Locale;

/** Immersive console OTA: edge-to-edge atmosphere, actual blurred backdrop and focused status. */
final class PostlainUpdateDialog {
 final Activity activity;
 final Dialog dialog;
 final TextView title,detail,status,primary,secondary,metric,steps;
 final ProgressBar bar;
 final Halo halo;
 final float scale;
 private boolean locked=false;
 boolean isShowing(){return dialog.isShowing();}
 void dismiss(){if(dialog.isShowing())dialog.dismiss();}
 private int px(float n){return Math.max(1,Math.round(n*scale));}
 private static GradientDrawable gradient(int[] colors,int radius,int stroke){
  GradientDrawable shape=new GradientDrawable(GradientDrawable.Orientation.TL_BR,colors);
  shape.setCornerRadius(radius);
  if(stroke!=0)shape.setStroke(1,stroke);
  return shape;
 }
 private TextView label(String text,int size,int color,boolean bold){
  TextView v=new TextView(activity);
  v.setText(text);v.setTextColor(color);
  v.setTextSize(TypedValue.COMPLEX_UNIT_PX,px(size));
  v.setTypeface(Typeface.create(bold?"sans-serif-medium":"sans-serif",Typeface.NORMAL));
  v.setIncludeFontPadding(false);v.setGravity(Gravity.CENTER_VERTICAL);
  return v;
 }
 private void place(FrameLayout parent,View child,int width,int height,int gravity,int left,int top,int right,int bottom){
  FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(width,height,gravity);
  lp.setMargins(px(left),px(top),px(right),px(bottom));
  parent.addView(child,lp);
 }
 private TextView action(String caption,boolean filled){
  TextView t=label(caption,23,Color.WHITE,true);
  t.setGravity(Gravity.CENTER);
  t.setFocusable(true);t.setClickable(true);
  t.setBackground(gradient(filled?new int[]{0xff4c76b1,0xff294b86}:new int[]{0x8051688e,0x80354462},
   px(48),filled?0xffb0d4ff:0x8898b1d9));
  t.setOnFocusChangeListener((v,focused)->v.animate().scaleX(focused?1.04f:1f).scaleY(focused?1.04f:1f).setDuration(180).start());
  return t;
 }
 private PostlainUpdateDialog(Activity a,int current,int latest,String versionName,String changelog,boolean mandatory){
  activity=a;
  DisplayMetrics m=a.getResources().getDisplayMetrics();
  scale=Math.min(m.widthPixels/1920f,m.heightPixels/900f);
  dialog=new Dialog(a);
  dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
  FrameLayout root=new FrameLayout(a);
  root.setBackgroundColor(0xff030711);
  GlassMotionView atmosphere=new GlassMotionView(a);
  atmosphere.setBaseColor(0xff050a16);
  root.addView(atmosphere,new FrameLayout.LayoutParams(-1,-1));
  View shade=new View(a);
  shade.setBackground(gradient(new int[]{0xa6030918,0x99121a30,0xd0040813},0,0));
  root.addView(shade,new FrameLayout.LayoutParams(-1,-1));

  int cw=Math.round(m.widthPixels*.91f);
  int ch=Math.round(m.heightPixels*.81f);
  FrameLayout glass=new FrameLayout(a);
  glass.setBackground(gradient(new int[]{0xab192c48,0xd2111b32,0xdb0a1222},px(28),0x887d9bcb));
  glass.setClipToOutline(true);
  Bitmap backdrop=FrostedGlass.capture(a.getWindow().getDecorView());
  if(backdrop!=null)FrostedGlass.attach(glass,backdrop);
  View smoked=new View(a);
  smoked.setBackground(gradient(new int[]{0x98192a45,0xc3121d34,0xe2081122},px(28),0x668aa8d5));
  glass.addView(smoked,new FrameLayout.LayoutParams(-1,-1));
  FrameLayout.LayoutParams gp=new FrameLayout.LayoutParams(cw,ch,Gravity.CENTER);
  root.addView(glass,gp);

  View accent=new View(a);
  accent.setBackground(gradient(new int[]{0xffa5caff,0xff567aa9,0x005878ba},px(4),0));
  place(glass,accent,px(3),ch-px(120),Gravity.TOP|Gravity.LEFT,0,px(60),0,0);

  TextView eyebrow=label("P O S T L A I N   /   C O N T I N U U M",20,0xffb0caf4,true);
  place(glass,eyebrow,cw-px(320),px(40),Gravity.TOP|Gravity.LEFT,54,35,0,0);
  TextView ver=label("BUILD  "+latest,20,0xffc5d5f0,false);
  ver.setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL);
  place(glass,ver,px(250),px(40),Gravity.TOP|Gravity.RIGHT,0,35,54,0);
  View line=new View(a);line.setBackgroundColor(0x5d91acd2);
  place(glass,line,cw-px(108),Math.max(1,px(1)),Gravity.TOP|Gravity.LEFT,54,97,0,0);

  title=label("System update",72,0xfff5f8ff,true);
  title.setLetterSpacing(-.025f);
  place(glass,title,Math.round(cw*.60f),px(104),Gravity.TOP|Gravity.LEFT,54,129,0,0);
  detail=label("VERSION "+versionName+"    /    "+current+"  →  "+latest,25,0xffb3c6e3,false);
  place(glass,detail,Math.round(cw*.62f),px(50),Gravity.TOP|Gravity.LEFT,56,232,0,0);
  status=label(changelog.isEmpty()?"Preparing secure delivery":changelog,24,0xffd0ddf4,false);
  status.setMaxLines(2);
  place(glass,status,Math.round(cw*.59f),px(72),Gravity.TOP|Gravity.LEFT,56,304,0,0);

  halo=new Halo(a);
  place(glass,halo,px(298),px(298),Gravity.RIGHT|Gravity.CENTER_VERTICAL,0,10,px(115),0);

  metric=label("ESTABLISHING SECURE CONNECTION",21,0xffa5c2e9,false);
  place(glass,metric,cw-px(110),px(40),Gravity.BOTTOM|Gravity.LEFT,55,0,0,150);
  bar=new ProgressBar(a,null,android.R.attr.progressBarStyleHorizontal);
  bar.setMax(1000);bar.setProgress(0);
  bar.setProgressTintList(ColorStateList.valueOf(0xffa3cbff));
  bar.setProgressBackgroundTintList(ColorStateList.valueOf(0x7760779e));
  place(glass,bar,cw-px(110),px(9),Gravity.BOTTOM|Gravity.LEFT,55,0,0,130);
  steps=label("01   DOWNLOAD     /     02   VERIFY     /     03   INSTALL",19,0xff93a9c9,false);
  steps.setLetterSpacing(.08f);
  place(glass,steps,cw-px(110),px(42),Gravity.BOTTOM|Gravity.LEFT,56,0,0,45);

  LinearLayout actions=new LinearLayout(a);
  actions.setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL);
  secondary=action("LATER",false);primary=action("DOWNLOAD & INSTALL",true);
  actions.addView(secondary,new LinearLayout.LayoutParams(px(180),px(56)));
  LinearLayout.LayoutParams main=new LinearLayout.LayoutParams(px(280),px(56));
  main.leftMargin=px(14);actions.addView(primary,main);
  place(glass,actions,px(492),px(60),Gravity.BOTTOM|Gravity.RIGHT,0,0,54,32);
  secondary.setOnClickListener(v->dialog.dismiss());

  dialog.setContentView(root,new ViewGroup.LayoutParams(-1,-1));
  dialog.setCancelable(false);
  Window w=dialog.getWindow();
  if(w!=null){
   w.setBackgroundDrawable(new ColorDrawable(Color.BLACK));
   w.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
   w.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
   if(Build.VERSION.SDK_INT>=28){
    WindowManager.LayoutParams p=w.getAttributes();
    p.layoutInDisplayCutoutMode=WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
    w.setAttributes(p);
   }
  }
 }
 private void fullScreen(){
  dialog.show();
  Window w=dialog.getWindow();
  if(w!=null){
   w.setLayout(WindowManager.LayoutParams.MATCH_PARENT,WindowManager.LayoutParams.MATCH_PARENT);
   w.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|
    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY|View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|
    View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
  }
 }
 static PostlainUpdateDialog showAuto(Activity a,int current,int latest,String versionName,String changelog,boolean mandatory){
  if(a.isFinishing()||a.isDestroyed())return null;
  PostlainUpdateDialog ui=new PostlainUpdateDialog(a,current,latest,versionName,changelog,mandatory);
  ui.locked=true;
  ui.primary.setVisibility(View.GONE);ui.secondary.setVisibility(View.GONE);
  ui.setState("Preparing update","Retrieving signed POSTLAIN software…",true);
  ui.fullScreen();return ui;
 }
 static PostlainUpdateDialog show(Activity a,int current,int latest,String versionName,String changelog,boolean mandatory,
  java.util.function.Consumer<PostlainUpdateDialog> onDownload){
  if(a.isFinishing()||a.isDestroyed())return null;
  PostlainUpdateDialog ui=new PostlainUpdateDialog(a,current,latest,versionName,changelog,mandatory);
  ui.primary.setOnClickListener(v->{ui.primary.setVisibility(View.GONE);ui.secondary.setVisibility(View.GONE);
   ui.setState("Downloading","Secure transfer in progress…",true);onDownload.accept(ui);});
  ui.fullScreen();ui.primary.requestFocus();return ui;
 }
 void setState(String heading,String body,boolean showProgress){
  if(activity.isDestroyed())return;
  title.setText(heading);status.setText(body);
  bar.setVisibility(showProgress?View.VISIBLE:View.INVISIBLE);
 }
 void progress(long bytes,long total,double speed){
  if(activity.isDestroyed()||!dialog.isShowing())return;
  String amount=String.format(Locale.US,"%.1f MB",bytes/1048576d);
  String full=total>0?String.format(Locale.US," / %.1f MB",total/1048576d):"";
  String rate=String.format(Locale.US,"%.1f MB/s",speed/1048576d);
  metric.setText(amount+full+"    ·    "+rate);
  bar.setIndeterminate(total<=0);
  if(total>0){
   float ratio=Math.min(.98f,bytes/(float)total);
   bar.setProgress(Math.round(ratio*1000));
   halo.value(ratio,"DOWNLOADING");
  }
  title.setText("Installing the future");
  status.setText("Downloading verified POSTLAIN software");
 }
 void reconnecting(int attempt,long delay){
  if(activity.isDestroyed()||!dialog.isShowing())return;
  title.setText("Reconnecting");
  status.setText("Connection interrupted. Saved progress is safe.");
  metric.setText("AUTOMATIC RESUME    ·    "+(delay/1000)+"s"+(attempt>0?"    ·    TRY "+attempt:""));
  halo.setLabel("RECONNECTING");
  bar.setVisibility(View.VISIBLE);
 }
 void verified(){
  setState("Download verified","SHA-256 and Android signature checks passed.",true);
  metric.setText("SECURE DOWNLOAD COMPLETE");
  bar.setIndeterminate(false);bar.setProgress(1000);halo.value(1f,"VERIFIED");
 }
 void installing(){
  setState("Installing update","Applying the verified package through Android.",false);
  steps.setText("01   DOWNLOAD ✓     /     02   VERIFY ✓     /     03   INSTALL");
  halo.value(1f,"INSTALLING");
 }
 void error(String text,Runnable retry){
  setState("Update interrupted",text,false);
  halo.setLabel("FAILED");
  if(locked){locked=false;dialog.setCancelable(true);}
  primary.setVisibility(View.VISIBLE);secondary.setVisibility(View.VISIBLE);
  secondary.setText("CLOSE");secondary.setOnClickListener(v->dialog.dismiss());
  primary.setText("RETRY NOW");primary.setOnClickListener(v->{primary.setVisibility(View.GONE);
   secondary.setVisibility(View.GONE);setState("Reconnecting","Resuming secure transfer…",true);retry.run();});
 }
 private static final class Halo extends View {
  private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
  private float progress;
  private String label="STARTING";
  Halo(Activity a){super(a);setLayerType(View.LAYER_TYPE_SOFTWARE,null);}
  void value(float next,String text){progress=Math.max(0f,Math.min(1f,next));label=text;invalidate();}
  void setLabel(String text){label=text;invalidate();}
  @Override protected void onDraw(Canvas c){
   super.onDraw(c);
   float cx=getWidth()/2f,cy=getHeight()/2f;
   float r=Math.min(getWidth(),getHeight())*.37f;
   paint.setShader(new RadialGradient(cx,cy,r*1.35f,new int[]{0x443e7db8,0x1643679b,0x00152248},null,Shader.TileMode.CLAMP));
   paint.setStyle(Paint.Style.FILL);c.drawCircle(cx,cy,r*1.35f,paint);paint.setShader(null);
   paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(Math.max(3f,r*.065f));
   paint.setColor(0x557f9bc8);c.drawCircle(cx,cy,r,paint);
   paint.setStrokeCap(Paint.Cap.ROUND);
   paint.setShader(new SweepGradient(cx,cy,new int[]{0xffb9e7ff,0xff538ee0,0xffdaeaff,0xffb9e7ff},null));
   RectF rect=new RectF(cx-r,cy-r,cx+r,cy+r);
   c.drawArc(rect,-90,Math.max(3,progress*360),false,paint);
   paint.setShader(null);paint.setStyle(Paint.Style.FILL);
   paint.setColor(0xfff4f9ff);paint.setTypeface(Typeface.create("sans-serif-light",Typeface.NORMAL));
   paint.setTextSize(r*.42f);paint.setTextAlign(Paint.Align.CENTER);
   c.drawText(Math.round(progress*100)+"%",cx,cy+r*.10f,paint);
   paint.setColor(0xffa4c3ea);paint.setTextSize(r*.12f);
   paint.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
   c.drawText(label,cx,cy+r*.37f,paint);
  }
 }
}
