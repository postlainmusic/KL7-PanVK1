package com.postlain.kl7gpusystem;
import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;
import android.view.View;

/** Low-cost filmic atmosphere, derived from the focused game's colors.
 *  Real game artwork remains unobscured when available.
 */
final class HomeGlass extends View {
 private static final String SHADER=
 "uniform float2 res;uniform float time;uniform float3 accent;uniform float front;uniform float art;"+
 "half4 main(float2 xy){"+
 "float2 q=xy/res;float x=q.x;float y=q.y;float t=time;"+
 "float3 ink=float3(.008,.015,.034);"+
 "float3 tint=clamp(accent*1.4+float3(.02,.025,.055),0.0,1.0);"+
 "float3 bloomColor=mix(float3(.12,.19,.38),tint,.73);"+
 "float2 d=(q-float2(.72+.012*sin(t*.17),.46+.009*cos(t*.13)))*float2(1.2,1.05);"+
 "float mist=exp(-dot(d,d)*5.5);"+
 "float horizon=.86-.09*x+.016*sin(x*6.1+t*.16);"+
 "float light=exp(-abs(y-horizon)*110.0)*smoothstep(.07,.66,x);"+
 "float floor=exp(-abs(y-(horizon+.055))*23.0)*(1.0-y*.35);"+
 "float3 ribbons=bloomColor*(.065*floor+.12*light);"+
 "if(front>.5){"+
 "float transparency=(art>.5?.23:1.0);"+
 "return half4(half3(clamp(ribbons,0.0,1.0)),half(clamp((.085*floor+.23*light)*transparency,0.0,.20)));"+
 "}"+
 "float3 col=ink+bloomColor*(.25*mist+.05*floor)+ribbons;"+
 "col+=float3(.007,.015,.027)*(1.0-y);"+
 "return half4(half3(clamp(col,0.0,1.0)),half(1.0));"+
 "}";
 private final Paint paint=new Paint(3);
 private final boolean motion,front;
 private final long created=SystemClock.uptimeMillis();
 private RuntimeShader shader;
 private int accent=0xff5476b8;
 private boolean artworkPresent;
 HomeGlass(Context c,boolean motion,boolean front){
  super(c);this.motion=motion;this.front=front;
  if(android.os.Build.VERSION.SDK_INT>=33)try{
   shader=new RuntimeShader(SHADER);
  }catch(RuntimeException e){android.util.Log.w("PostlainGlass","Shader fallback",e);}
 }
 void setAccent(int color){accent=color;invalidate();}
 void setArtworkPresent(boolean present){artworkPresent=present;invalidate();}
 @Override protected void onDraw(Canvas c){
  if(getWidth()==0||getHeight()==0)return;
  float w=getWidth(),h=getHeight();
  if(shader!=null&&c.isHardwareAccelerated()){
   shader.setFloatUniform("res",w,h);
   shader.setFloatUniform("time",motion?(SystemClock.uptimeMillis()-created)/1000f:0f);
   shader.setFloatUniform("accent",Color.red(accent)/255f,Color.green(accent)/255f,Color.blue(accent)/255f);
   shader.setFloatUniform("front",front?1f:0f);
   shader.setFloatUniform("art",artworkPresent?1f:0f);
   paint.setShader(shader);c.drawRect(0,0,w,h,paint);paint.setShader(null);
  }else{
   int r=Color.red(accent),g=Color.green(accent),b=Color.blue(accent);
   int bloom=Color.argb(front?(artworkPresent?20:42):85,Math.max(45,r),Math.max(55,g),Math.max(90,b));
   if(!front){
    paint.setShader(new LinearGradient(0,0,w,h,new int[]{0xff060c1b,0xff101a30,0xff050a16},null,Shader.TileMode.CLAMP));
    c.drawRect(0,0,w,h,paint);paint.setShader(null);
   }
   paint.setShader(new RadialGradient(w*.73f,h*.46f,w*.68f,
    new int[]{bloom,0x00000000},null,Shader.TileMode.CLAMP));
   c.drawRect(0,0,w,h,paint);paint.setShader(null);
   if(front){
    paint.setColor(Color.argb(artworkPresent?18:48,r,g,b));
    paint.setStrokeWidth(Math.max(1f,w*.0015f));paint.setStyle(Paint.Style.STROKE);
    Path p=new Path();p.moveTo(0,h*.89f);
    p.cubicTo(w*.29f,h*.81f,w*.62f,h*.82f,w,h*.75f);
    c.drawPath(p,paint);paint.setStyle(Paint.Style.FILL);
   }
  }
  if(motion&&isShown()&&hasWindowFocus())postInvalidateDelayed(33);
 }
 @Override public void onWindowFocusChanged(boolean f){super.onWindowFocusChanged(f);if(f)invalidate();}
}
