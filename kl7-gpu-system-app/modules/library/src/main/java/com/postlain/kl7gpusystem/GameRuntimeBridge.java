package com.postlain.kl7gpusystem;

import android.content.ClipData;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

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
final class GameRuntimeBridge {
    static final class Engine {
        final String label,packageName,className;
        Engine(String label,String packageName,String className){
            this.label=label;this.packageName=packageName;this.className=className;
        }
    }

    private GameRuntimeBridge(){}

    static List<Engine> find(ConsoleHost host,String type,Uri folder){
        String mime=RuntimeEngineProtocol.mime(type);
        if(mime==null||folder==null||!RuntimeEngineProtocol.shareableScheme(folder.getScheme()))
            return Collections.emptyList();
        Intent request=new Intent(RuntimeEngineProtocol.ACTION);
        request.addCategory(Intent.CATEGORY_DEFAULT);
        request.setDataAndType(folder,mime);
        PackageManager pm=host.getPackageManager();
        List<ResolveInfo> available;
        try{
            available=pm.queryIntentActivities(request,PackageManager.MATCH_DEFAULT_ONLY|
                PackageManager.GET_META_DATA);
        }catch(RuntimeException failure){
            Log.w("POSTLAIN_RUNTIME","External engine discovery failed",failure);
            PostlainLogger.error("runtime","ENGINE_DISCOVERY",failure);
            return Collections.emptyList();
        }
        ArrayList<Engine> verified=new ArrayList<>();
        for(ResolveInfo candidate:available){
            ActivityInfo activity=candidate.activityInfo;
            if(activity==null||!activity.exported||activity.packageName==null||
               activity.name==null||activity.packageName.equals(host.getPackageName()))
                continue;
            Bundle meta=activity.metaData;
            if(meta==null||meta.getInt(RuntimeEngineProtocol.META_VERSION,-1)!=
                 RuntimeEngineProtocol.VERSION||
               !RuntimeEngineProtocol.supports(
                  meta.getString(RuntimeEngineProtocol.META_TYPES),type))continue;
            String label=String.valueOf(candidate.loadLabel(pm));
            if(label.isEmpty())label=activity.packageName;
            verified.add(new Engine(label,activity.packageName,activity.name));
        }
        return verified;
    }

    static void launch(ConsoleHost host,String title,String type,Uri folder,Engine engine){
        if(folder==null||!RuntimeEngineProtocol.shareableScheme(folder.getScheme())){
            host.showInfo("POSTLAIN GAME RUNTIME",
                "Select the game folder through Android's folder picker first. "+
                "File paths cannot be granted safely to an external engine.");
            return;
        }
        // Re-query immediately before dispatch: an uninstalled/replaced engine
        // must not receive a persisted library folder without new selection.
        boolean stillAvailable=false;
        for(Engine current:find(host,type,folder)){
            if(current.packageName.equals(engine.packageName)&&
               current.className.equals(engine.className)){stillAvailable=true;break;}
        }
        if(!stillAvailable){
            host.showInfo("POSTLAIN GAME RUNTIME",
                "Compatible engine is no longer available. Refresh Library.");
            return;
        }
        try{
            Intent request=new Intent(RuntimeEngineProtocol.ACTION);
            request.addCategory(Intent.CATEGORY_DEFAULT);
            request.setDataAndType(folder,RuntimeEngineProtocol.mime(type));
            request.setClassName(engine.packageName,engine.className);
            request.setClipData(ClipData.newUri(host.getContentResolver(),"POSTLAIN game tree",folder));
            request.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            request.putExtra(RuntimeEngineProtocol.EXTRA_VERSION,RuntimeEngineProtocol.VERSION);
            request.putExtra(RuntimeEngineProtocol.EXTRA_TYPE,type);
            request.putExtra(RuntimeEngineProtocol.EXTRA_TITLE,title);
            GtaRuntimeProfile profile=RuntimeSettingsStore.current(host,type);
            String session=RuntimeSessionJournal.create(host,type,engine.packageName);
            RuntimeSessionJournal.transition(host,session,RuntimeSessionState.Stage.PREFLIGHT);
            RuntimeSessionJournal.transition(host,session,RuntimeSessionState.Stage.PREPARED);
            RuntimeDriverQualification.Driver driver=RuntimeDriverQualification.select(
                null,null,null,System.currentTimeMillis());
            request.putExtra(RuntimeEngineProtocol.EXTRA_DRIVER,driver.name());
            request.putExtra(RuntimeEngineProtocol.EXTRA_SESSION_ID,session);
            request.putExtra(RuntimeEngineProtocol.EXTRA_PROFILE_MODE,profile.mode.name());
            request.putExtra(RuntimeEngineProtocol.EXTRA_PROFILE_REVISION,GtaRuntimeProfile.REVISION);
            request.putExtra(RuntimeEngineProtocol.EXTRA_RENDER_WIDTH,profile.width);
            request.putExtra(RuntimeEngineProtocol.EXTRA_RENDER_HEIGHT,profile.height);
            request.putExtra(RuntimeEngineProtocol.EXTRA_RENDER_SCALE,profile.renderScalePercent);
            request.putExtra(RuntimeEngineProtocol.EXTRA_TARGET_FPS,profile.targetFps);
            request.putExtra(RuntimeEngineProtocol.EXTRA_QUALITY,profile.quality);
            host.startActivity(request);
            RuntimeSessionJournal.transition(host,session,RuntimeSessionState.Stage.DISPATCHED);
            PostlainLogger.info("runtime","ENGINE_HANDOFF",type+" session="+session+" profile="+profile.mode+" driver="+driver);
            Log.i("POSTLAIN_RUNTIME","External engine handoff requested; game="+type+
                " engine="+engine.packageName+" driver="+driver+" session="+session);
        }catch(RuntimeException failure){
            // Session IDs are scoped to the current handoff; do not label gameplay confirmed.
            RuntimeSessionJournal.failCurrent(host);
            Log.e("POSTLAIN_RUNTIME","Engine launch failed",failure);
            PostlainLogger.error("runtime","ENGINE_LAUNCH",failure);
            host.showInfo("POSTLAIN GAME RUNTIME",
                "Engine could not start: "+failure.getClass().getSimpleName()+
                ". No game files were modified.");
        }
    }

    // This known companion does NOT implement Runtime V1. Opening its
    // launcher is a separate, explicit user action, not a game-data handoff.
    private static final String GTA_NATIVE_COMPANION="com.thegwchr.fuzzy";

    static boolean companionAvailable(ConsoleHost host){
        try{
            android.content.pm.ApplicationInfo info=host.getPackageManager()
                .getApplicationInfo(GTA_NATIVE_COMPANION,0);
            return info.enabled&&host.getPackageManager()
                .getLaunchIntentForPackage(GTA_NATIVE_COMPANION)!=null;
        }catch(PackageManager.NameNotFoundException|SecurityException missing){
            return false;
        }
    }

    static void openCompanion(ConsoleHost host){
        if(!companionAvailable(host)){
            host.showInfo("GAME ENGINE","No compatible native companion is installed.");
            return;
        }
        Intent launch=host.getPackageManager()
            .getLaunchIntentForPackage(GTA_NATIVE_COMPANION);
        if(launch==null){
            host.showInfo("GAME ENGINE","The companion has no launcher activity.");
            return;
        }
        try{
            // No undocumented extras or arbitrary SAF URI leakage.
            host.startActivity(launch);
            PostlainLogger.info("runtime","COMPANION_LAUNCH","Companion opened; gameplay unverified");
            Log.i("POSTLAIN_RUNTIME","Native companion launched; gameplay unverified");
        }catch(RuntimeException failure){
            Log.w("POSTLAIN_RUNTIME","Companion launch failed",failure);
            PostlainLogger.error("runtime","COMPANION_LAUNCH_FAILED",failure);
            host.showInfo("GAME ENGINE",
                "Android could not open the companion: "+
                failure.getClass().getSimpleName());
        }
    }

}
