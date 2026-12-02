package com.postlain.kl7gpusystem

import android.content.Intent
import android.os.Handler
import android.view.KeyEvent
import android.view.View
import java.util.function.Function

/** Stable shell-to-feature boundary. No feature implementation belongs to Core. */
interface CoreFeaturePort {
    interface Audio {
        fun setVolume(value:Int)
        fun setAmbient(active:Boolean)
        fun cue(index:Int):Boolean
        fun close()
    }
    interface Background {
        fun view():View
        fun setSceneAnimated(enabled:Boolean)
        fun setEnvironment(palette:Int,phase:Float,energy:Float)
        fun clearArtwork()
    }
    fun createAudio():Audio
    fun createBackground(motion:Boolean):Background
    fun createGlass(color:Int,motion:Boolean):View
    fun stopGlass(view:View):Boolean
    fun showWelcome(handler:Handler,sound:Boolean,chime:Runnable,home:Runnable,
                    localization:Function<String,String>)
    fun cancelWelcome()
    fun handleWelcomeKey(event:KeyEvent):Boolean
    fun updaterSafeForModuleActivation():Boolean
    fun updaterResult(intent:Intent?)
    fun updaterInit()
    fun updaterForeground(foreground:Boolean)
    fun updaterActivityState(playback:Boolean,outsideLauncher:Boolean)
    fun updaterStop()
    fun updaterCheck(manual:Boolean)
    fun updaterVersion():String
    fun updaterCode():Int
    fun updaterState():String
    fun observeModuleActivation(callback:Runnable)
    fun driverDirectory():String
    fun stopModuleObserving()
    fun storageFirstRun()
    fun storageResume()
    fun storageResult(requestCode:Int,resultCode:Int,data:Intent?):Boolean
}
