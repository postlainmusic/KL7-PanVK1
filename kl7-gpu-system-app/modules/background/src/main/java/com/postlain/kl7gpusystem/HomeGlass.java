package com.postlain.kl7gpusystem;
import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;
import android.view.View;
final class HomeGlass extends View {
 private static final String SHADER=
 "uniform float2 res;uniform float time;uniform float3 accent;uniform float front;half4 main(float2 xy){"+
 "float2 q=xy/res;float x=q.x;float y=q.y;float t=time;"+
 "float3 col=float3(.019,.027,.061);float alpha=1.0;"+
 "float glow=exp(-length((q-float2(.76,.53))*float2(1.1,1.4))*2.4);"+
 "col+=accent*glow*.18+float3(.025,.06,.14)*(1.0-y);"+
 "float3 ribbons=float3(0.0);float mask=0.0;"+
 "for(int i=0;i<4;i++){float k=float(i);"+
 "float center=.79+k*.093-.20*x+.12*sin(x*4.4+k*.93+t*.15);"+
 "float d=y-center;float thick=.09+.01*k;"+
 "float body=smoothstep(.0,.013,d)*(1.0-smoothstep(thick*.66,thick,d));"+
 "float rim=exp(-abs(d)*210.0);float fold=exp(-abs(d-thick*.4)*125.0);"+
 "float sweep=pow(.5+.5*cos(x*7.0-t*.35+k),5.0);"+
 "float intensity=body*.19+rim*(.26+.55*sweep)+fold*.13;"+
 "float3 tint=mix(float3(.18,.38,.80),float3(.59,.32,.9),.5+.5*sin(x*3.5+k));"+
 "ribbons+=tint*intensity;mask+=body*.14+rim*.23+fold*.10;"+
 "}"+
 "if(front>.5){col=ribbons*.65;alpha=clamp(mask,0.0,.40);}else{col+=ribbons*.85;}"+
 "return half4(half3(clamp(col,0.0,1.0)),half(alpha));}";
 private final Paint paint=new Paint(3);private final boolean motion,front;
 private final long created=SystemClock.uptimeMillis();private RuntimeShader shader;private int accent=0xff5476b8;
 HomeGlass(Context c,boolean motion,boolean front){super(c);this.motion=motion;this.front=front;
  if(android.os.Build.VERSION.SDK_INT>=33)try{shader=new RuntimeShader(SHADER);}catch(RuntimeException e){android.util.Log.e("PostlainGlass","Shader fallback",e);}
 }
 void setAccent(int color){accent=color;invalidate();}
 @Override protected void onDraw(Canvas c){
  if(getWidth()==0||getHeight()==0)return;
  if(shader!=null&&c.isHardwareAccelerated()){
   shader.setFloatUniform("res",(float)getWidth(),(float)getHeight());
   shader.setFloatUniform("time",motion?(SystemClock.uptimeMillis()-created)/1000f:0f);
   shader.setFloatUniform("accent",Color.red(accent)/255f,Color.green(accent)/255f,Color.blue(accent)/255f);
   shader.setFloatUniform("front",front?1f:0f);
   paint.setShader(shader);c.drawRect(0,0,getWidth(),getHeight(),paint);paint.setShader(null);
  }else{
   float w=getWidth(),h=getHeight();
   if(!front){paint.setShader(new LinearGradient(0,0,w,h,new int[]{0xff080e1d,0xff1b2c50,0xff070e21},null,Shader.TileMode.CLAMP));c.drawRect(0,0,w,h,paint);}
   for(int i=0;i<3;i++){float y=h*(.72f+i*.10f);Path path=new Path();path.moveTo(0,y);path.cubicTo(w*.25f,y+h*.21f,w*.65f,y-h*.28f,w,y-h*.20f);
    path.lineTo(w,y+h*.05f);path.cubicTo(w*.55f,y-h*.14f,w*.18f,y+h*.23f,0,y+h*.11f);path.close();
    paint.setShader(new LinearGradient(0,y,w,y-h*.18f,new int[]{0x081b437f,front?0x494c71ba:0x955077bb,0x031c3d7c},null,Shader.TileMode.CLAMP));c.drawPath(path,paint);}
   paint.setShader(null);
  }
  if(motion&&isShown()&&hasWindowFocus())postInvalidateDelayed(33);
 }
 @Override public void onWindowFocusChanged(boolean f){super.onWindowFocusChanged(f);if(f)invalidate();}
}
