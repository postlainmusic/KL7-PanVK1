package com.postlain.kl7gpusystem;
import android.app.Activity;import android.graphics.*;import android.os.Handler;import android.view.*;import android.view.animation.DecelerateInterpolator;import android.widget.*;import java.util.Random;
/** Startup-only cinematic identity. The canonical P mark is rendered exactly once. */
public final class WelcomeExperience{
 private WelcomeExperience(){}
 public static void show(Activity a,Handler h,boolean sound,Runnable play,Runnable done){
  FrameLayout scene=new FrameLayout(a);scene.setBackgroundColor(0xFF010308);a.setContentView(scene);scene.addView(new Atmosphere(a),new FrameLayout.LayoutParams(-1,-1));
  LinearLayout group=new LinearLayout(a);group.setGravity(Gravity.CENTER_VERTICAL);
  ImageView mark=new ImageView(a);mark.setImageResource(R.drawable.postlain_master);mark.setScaleType(ImageView.ScaleType.FIT_CENTER);int m=dp(a,104);group.addView(mark,new LinearLayout.LayoutParams(m,m));
  LinearLayout words=new LinearLayout(a);words.setOrientation(1);words.setGravity(Gravity.CENTER_VERTICAL);
  TextView eyebrow=label(a,"WELCOME TO",10,0xFFABBED7);eyebrow.setLetterSpacing(.34f);words.addView(eyebrow);
  float wd=a.getResources().getDisplayMetrics().widthPixels/a.getResources().getDisplayMetrics().density;
  TextView title=label(a,"POSTLAIN LAUNCHER",Math.max(18,Math.min(27,wd*.034f)),0xFFF2F6FC);title.setLetterSpacing(.12f);title.setAlpha(0f);
  LinearLayout.LayoutParams tp=new LinearLayout.LayoutParams(-2,-2);tp.topMargin=dp(a,8);words.addView(title,tp);
  LinearLayout.LayoutParams wp=new LinearLayout.LayoutParams(-2,-2);wp.leftMargin=dp(a,25);group.addView(words,wp);scene.addView(group,new FrameLayout.LayoutParams(-2,dp(a,120),Gravity.CENTER));
  Spinner spinner=new Spinner(a);FrameLayout.LayoutParams sp=new FrameLayout.LayoutParams(dp(a,42),dp(a,42),Gravity.CENTER);sp.topMargin=dp(a,132);scene.addView(spinner,sp);
  group.post(()->group.setTranslationX((group.getWidth()-mark.getWidth())*.5f));if(sound&&play!=null)play.run();
  h.postDelayed(()->{group.animate().translationX(0).setDuration(1050).setInterpolator(new DecelerateInterpolator()).start();mark.animate().scaleX(1).scaleY(1).setDuration(1050).setInterpolator(new DecelerateInterpolator()).start();title.animate().alpha(1).setStartDelay(430).setDuration(850).setInterpolator(new DecelerateInterpolator()).start();spinner.animate().alpha(1).setDuration(600).start();},650);
  h.postDelayed(()->scene.animate().alpha(0).setDuration(720).withEndAction(done).start(),4300);
 }
 private static int dp(Activity a,float v){return Math.round(v*a.getResources().getDisplayMetrics().density);}
 private static TextView label(Activity a,String s,float size,int color){TextView t=new TextView(a);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setIncludeFontPadding(false);t.setTypeface(android.graphics.Typeface.create("sans-serif",1));return t;}
 private static final class Atmosphere extends View{
  final Paint p=new Paint(3);final float[] x=new float[104],y=new float[104],r=new float[104],op=new float[104];final long start=System.nanoTime();
  Atmosphere(Activity a){super(a);Random q=new Random(71029);for(int i=0;i<x.length;i++){x[i]=q.nextFloat();y[i]=q.nextFloat();r[i]=.45f+q.nextFloat()*1.35f;op[i]=.12f+q.nextFloat()*.52f;}}
  int dp(float v){return Math.round(v*getResources().getDisplayMetrics().density);}
  @Override protected void onDraw(Canvas c){float w=getWidth(),h=getHeight(),cx=w*.5f,cy=h*.48f,t=(System.nanoTime()-start)/1e9f;
   p.setShader(new LinearGradient(0,0,0,h,new int[]{0xFF020710,0xFF050D1B,0xFF010308},null,Shader.TileMode.CLAMP));c.drawRect(0,0,w,h,p);p.setShader(null);
   p.setShader(new RadialGradient(cx,cy,Math.max(w,h)*.58f,new int[]{0x663A6A9A,0x22213D62,0x00010308},null,Shader.TileMode.CLAMP));c.drawRect(0,0,w,h,p);p.setShader(null);
   c.save();c.rotate(-9,cx,cy);p.setStyle(Paint.Style.STROKE);for(int i=0;i<5;i++){p.setStrokeWidth(dp(i==0?1.2f:.65f));p.setColor(Color.argb(22+i*7,117,166,218));float rx=dp(112+i*66)+(float)Math.sin(t*.28+i)*dp(3);c.drawOval(cx-rx,cy-rx*.34f,cx+rx,cy+rx*.34f,p);}p.setStyle(Paint.Style.FILL);c.restore();
   for(int i=0;i<x.length;i++){float pulse=.72f+.28f*(float)Math.sin(t*(.7f+(i%5)*.13f)+i);p.setColor(Color.argb((int)(op[i]*pulse*180),177,207,239));c.drawCircle(x[i]*w,y[i]*h,dp(r[i]),p);}
   p.setShader(new LinearGradient(0,h*.68f,0,h,new int[]{0x00030710,0xAA030710,0xFF010308},null,Shader.TileMode.CLAMP));c.drawRect(0,h*.68f,w,h,p);p.setShader(null);p.setColor(0x173C638B);p.setStrokeWidth(dp(1));float hz=h*.79f;c.drawLine(0,hz,w,hz,p);
   for(int i=1;i<=8;i++){float yy=hz+(h-hz)*(i/8f)*(i/8f);c.drawLine(0,yy,w,yy,p);}for(int i=-8;i<=8;i++)c.drawLine(cx+i*dp(44),hz,cx+i*dp(145),h,p);postInvalidateDelayed(42);
  }
 }
 private static final class Spinner extends View{
  final Paint p=new Paint(3);float angle;boolean active=true;Spinner(Activity a){super(a);setAlpha(0);post(new Runnable(){public void run(){if(!active)return;angle+=7;invalidate();postDelayed(this,16);}});}
  @Override protected void onDetachedFromWindow(){active=false;super.onDetachedFromWindow();}
  @Override protected void onDraw(Canvas c){float x=getWidth()*.5f,y=getHeight()*.5f,r=12*getResources().getDisplayMetrics().density;p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(2*getResources().getDisplayMetrics().density);p.setStrokeCap(Paint.Cap.ROUND);for(int i=0;i<10;i++){p.setColor(Color.argb(48+i*19,150,198,244));c.drawArc(x-r,y-r,x+r,y+r,angle+i*36,21,false,p);}}
 }
}
