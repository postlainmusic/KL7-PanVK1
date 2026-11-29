package com.postlain.kl7gpusystem;
import android.graphics.*;import android.graphics.drawable.Drawable;
/** Icon-edge-colored atmospheric wallpaper for apps without usable banners. */
public final class AdaptiveArtwork {
 private AdaptiveArtwork(){}
 public static Bitmap fallback(Drawable icon,int edge){
  Bitmap b=Bitmap.createBitmap(320,180,Bitmap.Config.ARGB_8888);Canvas canvas=new Canvas(b);Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
  int r=Color.red(edge),g=Color.green(edge),bl=Color.blue(edge);
  p.setShader(new LinearGradient(0,0,320,180,new int[]{Color.rgb(Math.max(5,r/6),Math.max(8,g/6),Math.max(14,bl/6)),Color.rgb(Math.max(8,r/3),Math.max(12,g/3),Math.max(18,bl/3)),0xff07101c},null,Shader.TileMode.CLAMP));
  canvas.drawRect(0,0,320,180,p);p.setShader(null);
  if(icon!=null){Bitmap tiny=Bitmap.createBitmap(36,22,Bitmap.Config.ARGB_8888);Canvas t=new Canvas(tiny);
   Rect bounds=new Rect(icon.getBounds());icon.setBounds(13,1,34,22);icon.draw(t);icon.setBounds(bounds);
   p.setAlpha(170);canvas.drawBitmap(tiny,null,new Rect(70,-70,410,275),p);p.setAlpha(255);tiny.recycle();}
  p.setShader(new RadialGradient(225,90,210,new int[]{0x554b6cbe,0x184468a7,0x00000000},null,Shader.TileMode.CLAMP));
  canvas.drawRect(0,0,320,180,p);p.setShader(null);return b;
 }
}