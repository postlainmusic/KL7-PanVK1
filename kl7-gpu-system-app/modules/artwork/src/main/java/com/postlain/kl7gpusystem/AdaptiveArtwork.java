package com.postlain.kl7gpusystem;
import android.graphics.*;
import android.graphics.drawable.Drawable;
/** Premium, icon-color-matched fallback. Never scale an app icon into a fake game poster. */
public final class AdaptiveArtwork {
 private AdaptiveArtwork(){}
 public static Bitmap fallback(Drawable icon,int edge){
  final int w=480,h=270;
  Bitmap out=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
  Canvas canvas=new Canvas(out);
  Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
  int r=Color.red(edge),g=Color.green(edge),b=Color.blue(edge);
  int deep=Color.rgb(Math.max(5,r/16),Math.max(8,g/16),Math.max(19,b/13));
  int mid=Color.rgb(Math.max(10,r/6),Math.max(13,g/6),Math.max(28,b/5));
  p.setShader(new LinearGradient(0,0,w,h,new int[]{0xff070d1c,mid,deep},null,Shader.TileMode.CLAMP));
  canvas.drawRect(0,0,w,h,p);p.setShader(null);
  int glow=Color.argb(106,Math.max(50,r),Math.max(70,g),Math.max(100,b));
  p.setShader(new RadialGradient(w*.77f,h*.36f,w*.70f,new int[]{glow,0x203a4e89,0x00000000},null,Shader.TileMode.CLAMP));
  canvas.drawRect(0,0,w,h,p);p.setShader(null);
  p.setColor(0x1fbbd0ff);p.setStrokeWidth(1.1f);p.setStyle(Paint.Style.STROKE);
  canvas.drawArc(new RectF(w*.34f,-h*.60f,w*1.20f,h*1.28f),198,110,false,p);
  p.setStyle(Paint.Style.FILL);
  return out;
 }
}
