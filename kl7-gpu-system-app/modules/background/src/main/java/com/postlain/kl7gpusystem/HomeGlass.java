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
 "float2 p=xy/res;float x=p.x;float y=p.y;float t=time;"+
 "float3 ink=float3(.008,.015,.034);"+
 "float3 tint=clamp(accent*1.45+float3(.055,.040,.13),0.0,1.0);"+
 "float3 violet=float3(.47,.27,.88);"+
 "float curve=.71-.12*sin((x-.13)*2.8)+.024*sin(x*9.0+t*.16);"+
 "float d=abs(y-curve);"+
 "float thin=exp(-d*280.0);float halo=exp(-d*40.0);"+
 "float wave2=.91-.085*sin((x+.20)*3.15+t*.095);"+
 "float thin2=exp(-abs(y-wave2)*220.0);"+
 "float reflection=smoothstep(.65,.93,y)*exp(-abs(y-(1.35-curve)) * 15.0);"+
 "float floorGlow=exp(-pow((y-.83)*7.0,2.0))*(.42+.58*x);"+
 "float3 ribbon=mix(tint,violet,.35)*(thin*.68+halo*.20+thin2*.22+floorGlow*.12+reflection*.13);"+
 "if(front>.5){float fade=art>.5?.72:1.0;"+
 "return half4(half3(clamp(ribbon,0.0,1.0)),half(clamp((thin*.65+halo*.17+thin2*.25+floorGlow*.08)*fade,0.0,.72)));}"+
 "float3 col=ink+mix(tint,violet,.28)*(.15*exp(-pow((x-.78)*2.1,2.0))+.11*floorGlow)+ribbon;"+
 "col+=float3(.012,.015,.026)*(1.0-y);"+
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
    paint.setColor(Color.argb(artworkPresent?125:185,r,g,b));
    paint.setStrokeWidth(Math.max(1f,w*.0015f));paint.setStyle(Paint.Style.STROKE);
    Path p=new Path();p.moveTo(0,h*.72f);
    p.cubicTo(w*.25f,h*.56f,w*.64f,h*.82f,w,h*.69f);
    c.drawPath(p,paint);paint.setStyle(Paint.Style.FILL);
   }
  }
  if(motion&&isShown()&&hasWindowFocus())postInvalidateDelayed(33);
 }
 @Override public void onWindowFocusChanged(boolean f){super.onWindowFocusChanged(f);if(f)invalidate();}
}
