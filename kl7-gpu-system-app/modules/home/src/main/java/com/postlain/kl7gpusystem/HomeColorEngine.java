package com.postlain.kl7gpusystem;
import android.graphics.*;
import android.graphics.drawable.*;

/** Sample dominant visible edge color, preserving white adaptive-icon backgrounds. */
public final class HomeColorEngine {
 private HomeColorEngine(){}
 static int edge(Drawable d){
  if(d==null)return 0xff283b59;
  if(d instanceof AdaptiveIconDrawable){
   Drawable bg=((AdaptiveIconDrawable)d).getBackground();
   if(bg instanceof ColorDrawable){int c=((ColorDrawable)bg).getColor();if(Color.alpha(c)>230)return c;}
  }
  Bitmap bm=Bitmap.createBitmap(72,72,Bitmap.Config.ARGB_8888);
  Canvas cv=new Canvas(bm);Rect old=new Rect(d.getBounds());
  d.setBounds(0,0,72,72);d.draw(cv);d.setBounds(old);
  long[] sum=new long[3];int n=0;
  for(int y=0;y<72;y+=2)for(int x=0;x<72;x+=2){
   if(x>=12&&x<60&&y>=12&&y<60)continue;
   int c=bm.getPixel(x,y);if(Color.alpha(c)<220)continue;
   sum[0]+=Color.red(c);sum[1]+=Color.green(c);sum[2]+=Color.blue(c);n++;
  }bm.recycle();
  return n==0?0xff283b59:Color.rgb((int)(sum[0]/n),(int)(sum[1]/n),(int)(sum[2]/n));
 }
 static int blend(int a,int b,float t){return Color.rgb(channel(Color.red(a),Color.red(b),t),channel(Color.green(a),Color.green(b),t),channel(Color.blue(a),Color.blue(b),t));}
 static int shade(int c,float t){return Color.rgb(channel(0,Color.red(c),t),channel(0,Color.green(c),t),channel(0,Color.blue(c),t));}
 private static int channel(int a,int b,float t){return Math.max(0,Math.min(255,Math.round(a+(b-a)*t)));}
 static boolean light(int c){return Color.luminance(c)>.44;}
 static int accent(int c){return Color.luminance(c)>.72?0xff91bfff:blend(c,0xff9e8aff,.35f);}
}