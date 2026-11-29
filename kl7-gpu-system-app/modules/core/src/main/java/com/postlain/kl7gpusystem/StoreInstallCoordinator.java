package com.postlain.kl7gpusystem;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.LauncherApps;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.os.Process;
import android.os.UserHandle;
import android.util.Log;
import java.util.List;

/**
 * Play Store install handoff for unrooted devices.
 * The launcher never pretends to download Play APKs or to silently install them.
 * Pending package and Cinema focus survive activity recreation.
 */
final class StoreInstallCoordinator {
    private static final String TAG="PostlainStore";
    private static final String KEY_PACKAGE="pendingInstallPackageName";
    private static final String KEY_FOCUS="pendingInstallFocusPackageName";
    private static final String KEY_VISITED="pendingInstallStoreVisited";
    private static final String KEY_ADDED="pendingInstallPackageAdded";
    private final ConsoleHost host;
    private final SharedPreferences preferences;
    private LauncherApps launcherApps;
    private LauncherApps.Callback callback;

    StoreInstallCoordinator(ConsoleHost host){
        this.host=host;
        this.preferences=host.getSharedPreferences(ConsoleHost.PREFS,Context.MODE_PRIVATE);
    }

    void register(){
        try{
            launcherApps=(LauncherApps)host.getSystemService(Context.LAUNCHER_APPS_SERVICE);
            if(launcherApps==null)return;
            callback=new LauncherApps.Callback(){
                @Override public void onPackageAdded(String pkg,UserHandle user){
                    if(!Process.myUserHandle().equals(user))return;
                    host.runOnUiThread(()->packageChanged(pkg,true));
                }
                @Override public void onPackageRemoved(String pkg,UserHandle user){
                    if(!Process.myUserHandle().equals(user))return;
                    host.runOnUiThread(()->packageChanged(pkg,false));
                }
                @Override public void onPackageChanged(String pkg,UserHandle user){
                    if(!Process.myUserHandle().equals(user))return;
                    host.runOnUiThread(()->packageChanged(pkg,false));
                }
                @Override public void onPackagesAvailable(String[] pkgs,UserHandle user,boolean replacing){
                    host.runOnUiThread(()->refresh());
                }
                @Override public void onPackagesUnavailable(String[] pkgs,UserHandle user,boolean replacing){
                    host.runOnUiThread(()->refresh());
                }
            };
            launcherApps.registerCallback(callback);
        }catch(RuntimeException err){Log.w(TAG,"LauncherApps callback unavailable; onResume fallback remains active",err);callback=null;}
    }

    void dispose(){
        if(launcherApps!=null&&callback!=null)try{launcherApps.unregisterCallback(callback);}catch(RuntimeException ignored){}
        launcherApps=null;callback=null;
    }

    boolean hasPending(){return !preferences.getString(KEY_PACKAGE,"").isEmpty();}

    void openStore(String packageName){
        if(packageName==null||packageName.isEmpty())return;
        preferences.edit()
            .putString(KEY_PACKAGE,packageName)
            .putString(KEY_FOCUS,packageName)
            .putBoolean(KEY_VISITED,false)
            .putBoolean(KEY_ADDED,false).apply();

        Intent store=new Intent(Intent.ACTION_VIEW,Uri.parse("market://details?id="+packageName));
        store.setPackage("com.android.vending");
        store.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try{
            host.startActivity(store);
            return;
        }catch(ActivityNotFoundException | SecurityException noPlay){
            // Android's documented web listing is the official fallback.
        }
        try{
            Intent web=new Intent(Intent.ACTION_VIEW,Uri.parse(
                "https://play.google.com/store/apps/details?id="+packageName));
            web.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            host.startActivity(web);
        }catch(ActivityNotFoundException | SecurityException noBrowser){
            clear();
            host.showInfo("GOOGLE PLAY UNAVAILABLE","No compatible Google Play or browser app is available.");
        }
    }

    void onPause(){
        // Only a real trip outside the launcher marks the store visit.
        if(hasPending())preferences.edit().putBoolean(KEY_VISITED,true).apply();
    }

    void onResume(){
        refresh();
        reconcileAfterReturn();
    }

    void afterConsoleReady(){
        if(hasPending()){
            refresh();
            reconcileAfterReturn();
        }
    }

    private void packageChanged(String pkg,boolean added){
        if(pkg==null)return;
        if(added&&pkg.equals(preferences.getString(KEY_PACKAGE,""))){
            preferences.edit().putBoolean(KEY_ADDED,true).apply();
        }
        refresh();
    }

    private void refresh(){
        if(host.isFinishing()||host.isDestroyed())return;
        // The launcher app catalogue, not only the Cinema row, must know about new apps.
        host.scanApps();
        if(host.stage!=null&&"CINEMA".equals(host.tab))host.refreshCinemaAppStates();
    }

    private void reconcileAfterReturn(){
        final String requested=preferences.getString(KEY_PACKAGE,"");
        if(requested.isEmpty()||!preferences.getBoolean(KEY_VISITED,false)||host.stage==null)return;
        boolean added=preferences.getBoolean(KEY_ADDED,false);
        String matched=matchingInstalledLauncher(requested);
        if(matched.isEmpty()&&added){
            // Play may announce installation a fraction before its launcher entry is visible.
            host.handler.postDelayed(()->finishReturn(requested),450);
            return;
        }
        finishReturn(requested);
    }

    private String matchingInstalledLauncher(String requested){
        for(ResolveInfo info:host.apps){
            if(info.activityInfo==null)continue;
            String current=info.activityInfo.packageName;
            if(requested.equals(current))return current;
            if("com.fplay.activity".equals(requested)&&"net.fptplay.ottbox".equals(current))return current;
            if("vieon.phim.tv".equals(requested)&&"com.vieon.tv".equals(current))return current;
        }
        return host.getPackageManager().getLaunchIntentForPackage(requested)!=null?requested:"";
    }

    private void finishReturn(String expected){
        if(host.isFinishing()||host.isDestroyed())return;
        if(!expected.equals(preferences.getString(KEY_PACKAGE,"")))return;
        host.scanApps();
        String actual=matchingInstalledLauncher(expected);
        if(!actual.isEmpty()){
            // Existing games remain explicitly selected; the newly installed media
            // application is enrolled in the Library as a normal app card.
            if(host.selectedPackages.add(actual))host.persistSelectedApps();
            Log.i(TAG,"Store install completed: "+actual);
        }else{
            Log.i(TAG,"Store visit ended without installing "+expected);
        }
        String focus=preferences.getString(KEY_FOCUS,expected);
        clear();
        if(host.stage!=null&&"CINEMA".equals(host.tab)){
            host.refreshCinemaAppStates();
            host.focusCinemaApp(focus);
        }
    }

    private void clear(){
        preferences.edit().remove(KEY_PACKAGE).remove(KEY_FOCUS)
            .remove(KEY_VISITED).remove(KEY_ADDED).apply();
    }
}
