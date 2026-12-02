package com.postlain.kl7gpusystem.lingua
import android.content.Context
import org.json.JSONObject

object CoreModuleCatalog {
 interface Provider {
  fun moduleVersion(context:Context,id:String):String
  fun dataModule(context:Context,id:String):JSONObject?
 }
 @Volatile private var provider:Provider?=null
 @JvmStatic fun install(next:Provider) { provider=next }
 @JvmStatic fun moduleVersion(context:Context,id:String):String = provider?.moduleVersion(context,id) ?: "bundled"
 @JvmStatic fun dataModule(context:Context,id:String):JSONObject? = provider?.dataModule(context,id)
}
