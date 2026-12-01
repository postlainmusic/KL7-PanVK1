package com.postlain.kl7gpusystem;

import android.content.Context;
import android.content.pm.FeatureInfo;
import android.content.pm.PackageManager;
import java.util.Locale;

/** Read-only Android Vulkan feature probe; never initializes native GPU drivers. */
final class RuntimeGpuProbe {
    private RuntimeGpuProbe(){}
    static String summary(Context context){
        try{
            PackageManager pm=context.getPackageManager();
            int vkVersion=0,hwLevel=-1;
            FeatureInfo[] features=pm.getSystemAvailableFeatures();
            if(features!=null)for(FeatureInfo feature:features){
                if(feature==null)continue;
                if(PackageManager.FEATURE_VULKAN_HARDWARE_VERSION.equals(feature.name))
                    vkVersion=feature.version;
                if(PackageManager.FEATURE_VULKAN_HARDWARE_LEVEL.equals(feature.name))
                    hwLevel=feature.version;
            }
            if(vkVersion<=0)return "Stock Vulkan: not advertised by Android; runtime unverified.";
            int major=vkVersion>>>22,minor=(vkVersion>>>12)&0x3ff;
            return String.format(Locale.ROOT,
                "Android Vulkan feature: %d.%d · Hardware level: %s\n"+
                "Actual render, driver compatibility and FPS: NOT TESTED.",
                major,minor,hwLevel>=0?String.valueOf(hwLevel):"unknown");
        }catch(RuntimeException failure){
            return "Vulkan feature query unavailable; real rendering not tested.";
        }
    }
}
