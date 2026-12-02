package com.postlain.kl7gpusystem.corepro
import android.app.ActivityManager
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.PowerManager

/** One-shot host resource snapshot; no daemon or listener. */
internal object AndroidResourceProbe {
 @JvmStatic fun sample(app:Context):CoreProResourcePolicy.Signals {
  var low=false;var powerSave=false;var validated=false;var metered=true
  var thermal=-1;var battery=-1
  try {
   val am=app.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
   if(am!=null){val info=ActivityManager.MemoryInfo();am.getMemoryInfo(info);low=info.lowMemory}
  }catch(_:RuntimeException){}
  try {
   val pm=app.getSystemService(Context.POWER_SERVICE) as? PowerManager
   if(pm!=null){powerSave=pm.isPowerSaveMode;thermal=pm.currentThermalStatus}
  }catch(_:RuntimeException){}
  try {
   val bm=app.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
   if(bm!=null){val value=bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);if(value in 0..100)battery=value}
  }catch(_:RuntimeException){}
  try {
   val cm=app.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
   if(cm!=null){
    val net=cm.activeNetwork;val cap=if(net==null)null else cm.getNetworkCapabilities(net)
    validated=cap?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)==true
    metered=cm.isActiveNetworkMetered
   }
  }catch(_:RuntimeException){}
  return CoreProResourcePolicy.Signals(low,thermal,powerSave,battery,validated,metered)
 }
}
