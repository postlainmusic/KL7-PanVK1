package com.postlain.kl7gpusystem
import android.content.Context
import android.content.pm.PackageManager
import java.util.Locale

/** Read-only Vulkan feature reporting, not a rendering qualification. */
internal object RuntimeGpuProbe {
 @JvmStatic fun summary(context:Context):String = try {
  val features=context.packageManager.systemAvailableFeatures
  var version=0;var level=-1
  for(feature in features.orEmpty()){
   if(feature.name==PackageManager.FEATURE_VULKAN_HARDWARE_VERSION)version=feature.version
   if(feature.name==PackageManager.FEATURE_VULKAN_HARDWARE_LEVEL)level=feature.version
  }
  if(version<=0)"Stock Vulkan: not advertised by Android; runtime unverified."
  else String.format(Locale.ROOT,
    "Android Vulkan feature: %d.%d · Hardware level: %s\nActual render, driver compatibility and FPS: NOT TESTED.",
    version ushr 22,(version ushr 12) and 0x3ff,if(level>=0)level.toString() else "unknown")
 }catch(_:RuntimeException){"Vulkan feature query unavailable; real rendering not tested."}
}
