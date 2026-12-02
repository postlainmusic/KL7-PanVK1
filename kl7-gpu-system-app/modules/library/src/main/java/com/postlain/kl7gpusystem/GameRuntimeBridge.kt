package com.postlain.kl7gpusystem

import android.content.ClipData
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.net.Uri
import android.os.Bundle
import android.util.Log
import java.util.ArrayList
import java.util.Collections
import java.util.List

/**
 * Non-root runtime discovery and consent-based SAF handoff. A game folder is
 * data, not an executable. A third-party engine must declare the exact v1
 * contract and game format before a launch option is shown.
 *
 * Protocol v1 external activity example:
 *   action: com.postlain.runtime.action.RUN_GAME_V1
 *   category: DEFAULT
 *   MIME: application/vnd.postlain.game.gta-v-native-data
 *   activity metadata:
 *     com.postlain.runtime.PROTOCOL_VERSION = 1
 *     com.postlain.runtime.SUPPORTED_GAME_TYPES = GTA_V_NATIVE_DATA
 *
 * Never dlopen or extract native libraries from another APK. Never grant broad
 * storage permissions or pass file:// URIs to external processes.
 */
class GameRuntimeBridge {
class Engine {
lateinit var label: String
lateinit var packageName: String
lateinit var className: String
constructor(label: String, packageName: String, className: String) {
            this.label=label
this.packageName=packageName
this.className=className

        }
}
private constructor() {}
companion object {
@JvmStatic fun find(host: FeatureHost, type: String, folder: Uri): MutableList<Engine> {
        var mime: String = RuntimeEngineProtocol.mime(type)

        if(mime==null||folder==null||!RuntimeEngineProtocol.shareableScheme(folder.getScheme()))
            return Collections.emptyList()

        var request: Intent = Intent(RuntimeEngineProtocol.ACTION)

        request.addCategory(Intent.CATEGORY_DEFAULT)

        request.setDataAndType(folder,mime)

        var pm: PackageManager = host.getPackageManager()

        List<ResolveInfo> available

        try{
            available=pm.queryIntentActivities(request,PackageManager.MATCH_DEFAULT_ONLY|
                PackageManager.GET_META_DATA)

        }catch (failure: RuntimeException){
            Log.w("POSTLAIN_RUNTIME","External engine discovery failed",failure)

            PostlainLogger.error("runtime","ENGINE_DISCOVERY",failure)

            return Collections.emptyList()

        }
        var verified: ArrayList<Engine> = ArrayList<>()

        for (candidate in available){
            var activity: ActivityInfo = candidate.activityInfo

            if(activity==null||!activity.exported||activity.packageName==null||
               activity.name==null||activity.packageName.equals(host.getPackageName()))
                continue

            var meta: Bundle = activity.metaData

            if(meta==null||meta.getInt(RuntimeEngineProtocol.META_VERSION,-1)!=
                 RuntimeEngineProtocol.VERSION||
               !RuntimeEngineProtocol.supports(
                  meta.getString(RuntimeEngineProtocol.META_TYPES),type))continue

            var label: String = String.valueOf(candidate.loadLabel(pm))

            if(label.isEmpty())label=activity.packageName

            verified.add(Engine(label,activity.packageName,activity.name))

        }
        return verified

    }
@JvmStatic fun launch(host: FeatureHost, title: String, type: String, folder: Uri, engine: Engine): Unit {
        if(folder==null||!RuntimeEngineProtocol.shareableScheme(folder.getScheme())){
            host.showInfo("POSTLAIN GAME RUNTIME",
                "Select the game folder through Android's folder picker first. "+
                "File paths cannot be granted safely to an external engine.")

            return

        }
        // Re-query immediately before dispatch: an uninstalled/replaced engine
        // must not receive a persisted library folder without selection.
        boolean stillAvailable=false

        for (current in find(host,type,folder)){
            if(current.packageName.equals(engine.packageName)&&
               current.className.equals(engine.className)){stillAvailable=true
break
}
        }
        if(!stillAvailable){
            host.showInfo("POSTLAIN GAME RUNTIME",
                "Compatible engine is no longer available. Refresh Library.")

            return

        }
        try{
            var request: Intent = Intent(RuntimeEngineProtocol.ACTION)

            request.addCategory(Intent.CATEGORY_DEFAULT)

            request.setDataAndType(folder,RuntimeEngineProtocol.mime(type))

            request.setClassName(engine.packageName,engine.className)

            request.setClipData(ClipData.newUri(host.getContentResolver(),"POSTLAIN game tree",folder))

            request.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)

            request.putExtra(RuntimeEngineProtocol.EXTRA_VERSION,RuntimeEngineProtocol.VERSION)

            request.putExtra(RuntimeEngineProtocol.EXTRA_TYPE,type)

            request.putExtra(RuntimeEngineProtocol.EXTRA_TITLE,title)

            var profile: GtaRuntimeProfile = RuntimeSettingsStore.current(host,type,folder)

            var session: String = RuntimeSessionJournal.create(host,type,engine.packageName)

            RuntimeSessionJournal.transition(host,session,RuntimeSessionState.Stage.PREFLIGHT)

            RuntimeSessionJournal.transition(host,session,RuntimeSessionState.Stage.PREPARED)

            RuntimeDriverQualification.Driver driver=RuntimeDriverQualification.select(
                null,null,null,System.currentTimeMillis())

            request.putExtra(RuntimeEngineProtocol.EXTRA_DRIVER,driver.name())

            request.putExtra(RuntimeEngineProtocol.EXTRA_SESSION_ID,session)

            request.putExtra(RuntimeEngineProtocol.EXTRA_PROFILE_MODE,profile.mode.name())

            request.putExtra(RuntimeEngineProtocol.EXTRA_PROFILE_REVISION,GtaRuntimeProfile.REVISION)

            request.putExtra(RuntimeEngineProtocol.EXTRA_RENDER_WIDTH,profile.width)

            request.putExtra(RuntimeEngineProtocol.EXTRA_RENDER_HEIGHT,profile.height)

            request.putExtra(RuntimeEngineProtocol.EXTRA_RENDER_SCALE,profile.renderScalePercent)

            request.putExtra(RuntimeEngineProtocol.EXTRA_TARGET_FPS,profile.targetFps)

            request.putExtra(RuntimeEngineProtocol.EXTRA_QUALITY,profile.quality)

            host.startActivity(request)

            RuntimeSessionJournal.transition(host,session,RuntimeSessionState.Stage.DISPATCHED)

            PostlainLogger.info("runtime","ENGINE_HANDOFF",type+" session="+session+" profile="+profile.mode+" driver="+driver)

            Log.i("POSTLAIN_RUNTIME","External engine handoff requested; game="+type+
                " engine="+engine.packageName+" driver="+driver+" session="+session)

        }catch (failure: RuntimeException){
            // Session IDs are scoped to the current handoff; do not label gameplay confirmed.
            RuntimeSessionJournal.failCurrent(host)

            Log.e("POSTLAIN_RUNTIME","Engine launch failed",failure)

            PostlainLogger.error("runtime","ENGINE_LAUNCH",failure)

            host.showInfo("POSTLAIN GAME RUNTIME",
                "Engine could not start: "+failure.javaClass.simpleName+
                ". No game files were modified.")

        }
    }
}

}

