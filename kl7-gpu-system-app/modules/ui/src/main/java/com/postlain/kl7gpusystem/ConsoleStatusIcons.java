package com.postlain.kl7gpusystem;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.os.BatteryManager;
import android.view.InputDevice;
import android.view.View;

/** Small true-state system indicators; no fake Wi-Fi/controller states. */
final class ConsoleStatusIcons extends View {
 private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
 ConsoleStatusIcons(Context context){super(context);setFocusable(false);}
 private void pen(int color,float stroke){
  p.setColor(color);p.setStrokeWidth(stroke);p.setStrokeCap(Paint.Cap.ROUND);
  p.setStrokeJoin(Paint.Join.ROUND);p.setStyle(Paint.Style.STROKE);
 }
 private boolean connectedWifi(){
  try {
   ConnectivityManager cm=(ConnectivityManager)getContext().getSystemService(Context.CONNECTIVITY_SERVICE);
   NetworkCapabilities n=cm==null?null:cm.getNetworkCapabilities(cm.getActiveNetwork());
   return n!=null&&n.hasTransport(NetworkCapabilities.TRANSPORT_WIFI);
  }catch(Exception ignored){return false;}
 }
 private boolean gamepad(){
  for(int id:InputDevice.getDeviceIds()){
   InputDevice d=InputDevice.getDevice(id);
   if(d!=null&&(d.supportsSource(InputDevice.SOURCE_GAMEPAD)||d.supportsSource(InputDevice.SOURCE_JOYSTICK)))return true;
  }
  return false;
 }
 private int battery(){
  Intent b=getContext().registerReceiver(null,new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
  if(b==null)return -1;
  int level=b.getIntExtra(BatteryManager.EXTRA_LEVEL,-1);
  int scale=b.getIntExtra(BatteryManager.EXTRA_SCALE,100);
  return level<0?-1:Math.min(100,Math.max(0,level*100/Math.max(1,scale)));
 }
 @Override protected void onDraw(Canvas canvas){
  super.onDraw(canvas);
  if(getWidth()==0||getHeight()==0)return;
  canvas.save();canvas.scale(getWidth()/240f,getHeight()/70f);
  int active=0xffd9e8ff,inactive=0xff78849c;
  pen(connectedWifi()?active:inactive,3.5f);
  for(int i=0;i<3;i++){
   float r=13+i*9;
   canvas.drawArc(new RectF(37-r,42-r,37+r,42+r),224,92,false,p);
  }
  p.setStyle(Paint.Style.FILL);canvas.drawCircle(37,45,4,p);
  pen(gamepad()?active:inactive,3f);
  canvas.drawRoundRect(new RectF(94,20,159,54),13,13,p);
  canvas.drawLine(108,38,125,38,p);canvas.drawLine(116.5f,29.5f,116.5f,46.5f,p);
  p.setStyle(Paint.Style.FILL);canvas.drawCircle(144,33,3,p);canvas.drawCircle(151,41,3,p);
  int percent=battery();
  pen(percent<0?inactive:active,2.7f);
  canvas.drawRoundRect(new RectF(188,24,224,48),4,4,p);
  p.setStyle(Paint.Style.FILL);canvas.drawRoundRect(new RectF(225,31,229,41),1,1,p);
  if(percent>=0){
   p.setColor(percent<=15?0xfff29a9a:0xffa8d5ad);
   canvas.drawRoundRect(new RectF(192,28,192+28*percent/100f,44),2,2,p);
  }
  canvas.restore();
  if(isShown()&&hasWindowFocus())postInvalidateDelayed(30000);
 }
 @Override public void onWindowFocusChanged(boolean focus){
  super.onWindowFocusChanged(focus);if(focus)invalidate();
 }
}
