package com.postlain.kl7gpusystem

import android.content.Intent
import android.os.Handler
import android.view.KeyEvent
import android.view.View
import java.util.function.Function

/** APK-level wiring; runtime feature implementations stay outside shared Core. */
internal class AppFeaturePort(private val host:MainActivity):CoreFeaturePort {
    override fun createAudio():CoreFeaturePort.Audio {
        val audio=HomeAudio(host)
        return object:CoreFeaturePort.Audio {
            override fun setVolume(value:Int)=audio.setVolume(value)
            override fun setAmbient(active:Boolean)=audio.setAmbient(active)
            override fun cue(index:Int):Boolean=audio.cue(index)
            override fun close()=audio.close()
        }
    }
    override fun createBackground(motion:Boolean):CoreFeaturePort.Background {
        val background=MainBackground(host,motion)
        return object:CoreFeaturePort.Background {
            override fun view():View=background
            override fun setSceneAnimated(enabled:Boolean)=background.setSceneAnimated(enabled)
            override fun setEnvironment(palette:Int,phase:Float,energy:Float)=
                background.setEnvironment(palette,phase,energy)
            override fun clearArtwork() {
                for(layer in arrayOf(background.backdrop,background.previous,background.ambientFallback)) {
                    layer.animate().cancel()
                    layer.setImageDrawable(null)
                    layer.alpha=0f
                }
            }
        }
    }
    override fun createGlass(color:Int,motion:Boolean):View =
        GlassMotionView(host).apply { setBaseColor(color);setMotion(motion) }
    override fun stopGlass(view:View):Boolean {
        if(view !is GlassMotionView)return false
        view.stop()
        return true
    }
    override fun showWelcome(handler:Handler,sound:Boolean,chime:Runnable,home:Runnable,
                             localization:Function<String,String>) {
        WelcomeExperience.show(host,handler,sound,chime,home,localization)
    }
    override fun cancelWelcome()=WelcomeExperience.cancel()
    override fun handleWelcomeKey(event:KeyEvent):Boolean=WelcomeExperience.handleKey(event)
    override fun updaterSafeForModuleActivation():Boolean=PostlainUpdater.isSafeForModuleActivation()
    override fun updaterResult(intent:Intent?) { if (intent != null) PostlainUpdater.result(host,intent) }
    override fun updaterInit()=PostlainUpdater.init(host)
    override fun updaterForeground(foreground:Boolean)=PostlainUpdater.foreground(host,foreground)
    override fun updaterActivityState(playback:Boolean,outsideLauncher:Boolean)=
        PostlainUpdater.activityState(host,playback,outsideLauncher)
    override fun updaterStop()=PostlainUpdater.stop(host)
    override fun updaterCheck(manual:Boolean)=PostlainUpdater.check(host,manual)
    override fun updaterVersion():String=PostlainUpdater.version(host)
    override fun updaterCode():Int=PostlainUpdater.code(host)
    override fun updaterState():String=PostlainUpdater.state(host)
    override fun observeModuleActivation(callback:Runnable)=PostlainModuleManager.observeActivation(host,callback)
    override fun driverDirectory():String=PostlainModuleManager.driverDirectory(host) ?: host.applicationInfo.nativeLibraryDir
    override fun stopModuleObserving()=PostlainModuleManager.stopObserving(host)
    override fun storageFirstRun()=PostlainStorage.firstRun(host)
    override fun storageResume()=PostlainStorage.onResume(host)
    override fun storageResult(requestCode:Int,resultCode:Int,data:Intent?):Boolean=
        PostlainStorage.result(host,requestCode,resultCode,data)
}
