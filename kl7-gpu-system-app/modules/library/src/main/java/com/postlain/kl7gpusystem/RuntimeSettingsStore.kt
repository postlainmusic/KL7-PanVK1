package com.postlain.kl7gpusystem

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.os.Build
import com.postlain.foundation.PortableGamePreferences

/** Per-folder runtime hints; migrate legacy preferences at most once. */
internal object RuntimeSettingsStore {
    private const val NAME="postlain_runtime_hints_v1"
    private val FPS=intArrayOf(30,45,60)
    private val SCALES=intArrayOf(50,60,70,75,80,90,100)

    @JvmStatic fun forAndroid(mode:GtaRuntimeProfile.Mode?):GtaRuntimeProfile=
        GtaRuntimeProfile.forDeviceIdentifiers(Build.MANUFACTURER,Build.MODEL,Build.DEVICE,Build.PRODUCT,mode)
    private fun data(context:Context):SharedPreferences=context.getSharedPreferences(NAME,Context.MODE_PRIVATE)
    private fun group(type:String,folder:Uri):String=RuntimeSettingsIdentity.key(type,folder.toString())
    private fun entry(group:String,name:String):String="${group}_$name"
    private fun migrate(context:Context,type:String,folder:Uri) {
        val prefs=data(context)
        val root=group(type,folder)
        if(prefs.getBoolean(entry(root,"migrated"),false))return
        val legacy=RuntimeSettingsIdentity.legacyPrefix(type)
        val edit=prefs.edit()
        if(prefs.contains(entry(legacy,"mode")))
            edit.putString(entry(root,"mode"),prefs.getString(entry(legacy,"mode"),"ADAPTIVE"))
        for(option in arrayOf("resolution","scale","fps"))if(prefs.contains(entry(legacy,option)))
            edit.putInt(entry(root,option),prefs.getInt(entry(legacy,option),0))
        edit.putBoolean(entry(root,"migrated"),true).apply()
    }
    @JvmStatic fun mode(context:Context,type:String,folder:Uri):GtaRuntimeProfile.Mode {
        migrate(context,type,folder)
        return try { GtaRuntimeProfile.Mode.valueOf(data(context).getString(entry(group(type,folder),"mode"),"ADAPTIVE")!!) }
               catch (_:IllegalArgumentException) { GtaRuntimeProfile.Mode.ADAPTIVE }
               catch (_:NullPointerException) { GtaRuntimeProfile.Mode.ADAPTIVE }
    }
    @JvmStatic fun current(context:Context,type:String,folder:Uri):GtaRuntimeProfile {
        val requestedMode=mode(context,type,folder)
        val requested=forAndroid(requestedMode)
        if(requestedMode!=GtaRuntimeProfile.Mode.CUSTOM)return requested
        val p=data(context);val root=group(type,folder)
        val resolution=p.getInt(entry(root,"resolution"),2)
        val scale=p.getInt(entry(root,"scale"),75)
        val fps=p.getInt(entry(root,"fps"),30)
        return try { GtaRuntimeProfile.customized(requested,resolution,scale,fps) }
               catch (_:IllegalArgumentException) { GtaRuntimeProfile.customized(requested,2,75,30) }
    }
    @JvmStatic fun nextMode(context:Context,type:String,folder:Uri) {
        val next=GtaRuntimeProfile.Mode.valueOf(PortableGamePreferences.nextMode(mode(context,type,folder).name))
        data(context).edit().putString(entry(group(type,folder),"mode"),next.name).apply()
        PostlainLogger.info("runtime","PROFILE_MODE","${group(type,folder)} $next")
    }
    @JvmStatic fun nextResolution(context:Context,type:String,folder:Uri) {
        if(mode(context,type,folder)!=GtaRuntimeProfile.Mode.CUSTOM)return
        val name=entry(group(type,folder),"resolution")
        val prefs=data(context)
        prefs.edit().putInt(name,PortableGamePreferences.nextResolution(prefs.getInt(name,2))).apply()
    }
    @JvmStatic fun nextScale(context:Context,type:String,folder:Uri) {
        if(mode(context,type,folder)!=GtaRuntimeProfile.Mode.CUSTOM)return
        val name=entry(group(type,folder),"scale")
        val prefs=data(context)
        prefs.edit().putInt(name,PortableGamePreferences.nextChoice(prefs.getInt(name,75),SCALES)).apply()
    }
    @JvmStatic fun nextFps(context:Context,type:String,folder:Uri) {
        if(mode(context,type,folder)!=GtaRuntimeProfile.Mode.CUSTOM)return
        val name=entry(group(type,folder),"fps")
        val prefs=data(context)
        prefs.edit().putInt(name,PortableGamePreferences.nextChoice(prefs.getInt(name,30),FPS)).apply()
    }
}
