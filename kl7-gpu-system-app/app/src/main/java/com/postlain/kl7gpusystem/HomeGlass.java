package com.postlain.kl7gpusystem;
import android.content.Context;
import android.graphics.*;
import android.view.View;
final class HomeGlass extends View {
 private final Paint p=new Paint(3);private RuntimeShader shader;private final boolean motion;private final long start=android.os.SystemClock.uptimeMillis();
 HomeGlass(Context c,boolean motion){super(c);this.motion=motion;try{shader=new RuntimeShader(
 "uniform float2 size; uniform float time; half4 main(float2 xy){float2 q=xy/size; float x=q.x; float y=q.y; float3 col=float3(0.0); float a=0.0; "+
 "for(int i=0;i<3;i++){float k=float(i);float edge=0.91+k*0.14-0.20*x+0.10*sin(x*4.0+k*1.5+time*0.23);float d=y-edge;float width=0.12+0.03*sin(x*5.0+k);float u=clamp(d/width,0.0,1.0);float sheet=smoothstep(0.0,0.012,d)*(1.0-smoothstep(width*0.6,width,d));float rim=exp(-abs(d)*180.0);float halo=exp(-abs(d)*28.0);float spec=pow(0.5+0.5*cos(x*8.0-time*0.55+k),5.0);float3 tint=mix(float3(0.15,0.35,0.85),float3(0.48,0.24,0.82),0.5+0.5*sin(x*3.5+k));float strength=sheet*(0.12+0.24*sin(u*3.14159))+rim*(0.25+0.6*spec)+halo*0.10;col+=tint*strength;a+=strength;} "+
 "float top=0.09-0.30*x+0.12*sin(x*3.0+time*0.12);float d=y-top;float t=exp(-abs(d)*95.0)*0.20+smoothstep(0.0,0.01,d)*(1.0-smoothstep(0.02,0.13,d))*0.12;col+=float3(0.23,0.39,0.75)*t;a+=t;return half4(half3(min(col,float3(1.0))),half(clamp(a,0.0,1.0)));}");}catch(RuntimeException e){android.util.Log.w("HomeGlass","Shader",e);}}
 @Override protected void onDraw(Canvas c){if(getWidth()==0||getHeight()==0)return;if(shader!=null&&c.isHardwareAccelerated()){shader.setFloatUniform("size",(float)getWidth(),(float)getHeight());shader.setFloatUniform("time",motion?(android.os.SystemClock.uptimeMillis()-start)/1000f:0);p.setShader(shader);c.drawRect(0,0,getWidth(),getHeight(),p);}else{p.setShader(new LinearGradient(0,getHeight()*.7f,getWidth(),getHeight(),new int[]{0x00304a88,0x55394f9e,0x00304a88},null,Shader.TileMode.CLAMP));c.drawRect(0,getHeight()*.7f,getWidth(),getHeight(),p);}if(motion&&isShown()&&hasWindowFocus())postInvalidateDelayed(33);}
 @Override public void onWindowFocusChanged(boolean f){super.onWindowFocusChanged(f);if(f)invalidate();}
}
