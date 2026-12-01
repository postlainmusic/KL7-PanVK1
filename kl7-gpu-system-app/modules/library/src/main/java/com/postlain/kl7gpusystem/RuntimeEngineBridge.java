package com.postlain.kl7gpusystem;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.FeatureInfo;
import android.content.pm.PackageManager;
import android.util.Log;

/**
 * Non-root, non-invasive Android runtime handoff. Third-party engine binaries
 * stay in their own app; no copying, dlopen or driver injection.
 */
final class RuntimeEngineBridge {
    // Identified from the provided NGLauncher APK's AndroidManifest.xml.
    static final String PACKAGE="com.thegwchr.fuzzy";
    private static final String TAG="POSTLAIN_GAME_RUNTIME";
    private RuntimeEngineBridge(){}

    static boolean available(ConsoleHost host){
        try{
            ApplicationInfo info=host.getPackageManager().getApplicationInfo(PACKAGE,0);
            return info.enabled && host.getPackageManager().getLaunchIntentForPackage(PACKAGE)!=null;
        }catch(PackageManager.NameNotFoundException | SecurityException ex){
            return false;
        }
    }

    private static int hardwareVulkanVersion(ConsoleHost host){
        FeatureInfo[] features=host.getPackageManager().getSystemAvailableFeatures();
        if(features==null)return 0;
        for(FeatureInfo feature:features){
            if(PackageManager.FEATURE_VULKAN_HARDWARE_VERSION.equals(feature.name))
                return feature.version;
        }
        return 0;
    }

    static boolean vulkanAvailable(ConsoleHost host){
        return (hardwareVulkanVersion(host)>>>22)>0;
    }

    static String vulkanDescription(ConsoleHost host){
        int version=hardwareVulkanVersion(host);
        if((version>>>22)==0)return "Not reported by Android";
        return "Stock Vulkan "+(version>>>22)+"."+((version>>>12)&1023);
    }

    static void launch(ConsoleHost host){
        if(!available(host)||!vulkanAvailable(host)){
            host.showInfo("GAME RUNTIME","Compatible engine or Vulkan hardware unavailable.");
            return;
        }
        Intent intent=host.getPackageManager().getLaunchIntentForPackage(PACKAGE);
        if(intent==null){
            host.showInfo("GAME RUNTIME","No launchable activity exposed by the engine.");
            return;
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        try{
            // The companion owns its data grants; no invented deep-link extras.
            host.startActivity(intent);
            host.getSharedPreferences("postlain_game_runtime",0).edit()
                .putString("last_companion",PACKAGE)
                .putLong("last_handoff_at",System.currentTimeMillis()).apply();
            Log.i(TAG,"Companion launch requested; gameplay is not verified");
        }catch(ActivityNotFoundException | SecurityException failure){
            Log.w(TAG,"Companion launch failed",failure);
            host.showInfo("GAME RUNTIME","Android could not open the installed engine.");
        }
    }
}
