package com.postlain.kl7gpusystem.corepro;
import android.app.ActivityManager;
import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.BatteryManager;
import android.os.PowerManager;
/** Explicit on-resume snapshot, no daemon, listener, polling or new permission. */
final class AndroidResourceProbe {
 private AndroidResourceProbe(){}
 static CoreProResourcePolicy.Signals sample(Context app){
  boolean low=false,powerSave=false,validated=false,metered=true;int thermal=-1,battery=-1;
  try{
   ActivityManager am=(ActivityManager)app.getSystemService(Context.ACTIVITY_SERVICE);
   if(am!=null){ActivityManager.MemoryInfo info=new ActivityManager.MemoryInfo();am.getMemoryInfo(info);low=info.lowMemory;}
  }catch(RuntimeException ignored){}
  try{
   PowerManager pm=(PowerManager)app.getSystemService(Context.POWER_SERVICE);
   if(pm!=null){powerSave=pm.isPowerSaveMode();thermal=pm.getCurrentThermalStatus();}
  }catch(RuntimeException ignored){}
  try{
   BatteryManager bm=(BatteryManager)app.getSystemService(Context.BATTERY_SERVICE);
   if(bm!=null){int v=bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);if(v>=0&&v<=100)battery=v;}
  }catch(RuntimeException ignored){}
  try{
   ConnectivityManager cm=(ConnectivityManager)app.getSystemService(Context.CONNECTIVITY_SERVICE);
   if(cm!=null){Network net=cm.getActiveNetwork();NetworkCapabilities cap=net==null?null:cm.getNetworkCapabilities(net);
    validated=cap!=null&&cap.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
    metered=cm.isActiveNetworkMetered();}
  }catch(RuntimeException ignored){}
  return new CoreProResourcePolicy.Signals(low,thermal,powerSave,battery,validated,metered);
 }
}
