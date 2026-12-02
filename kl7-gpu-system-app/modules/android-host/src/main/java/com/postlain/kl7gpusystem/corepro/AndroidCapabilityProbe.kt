package com.postlain.kl7gpusystem.corepro

import android.Manifest
import android.app.AppOpsManager
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process
import java.util.EnumMap

/** Read-only capability observations; a capability never grants a permission. */
object AndroidCapabilityProbe {
    @JvmStatic fun inspect(context:Context):Map<CoreProCapabilities.Key,CoreProCapabilities.Entry> {
        val result=EnumMap<CoreProCapabilities.Key,CoreProCapabilities.Entry>(CoreProCapabilities.Key::class.java)
        fun put(key:CoreProCapabilities.Key,status:CoreProCapabilities.Status,reason:String) {
            result[key]=CoreProCapabilities.Entry(key,status,reason)
        }
        val pm=context.packageManager
        try {
            val roles=context.getSystemService(RoleManager::class.java)
            if(roles!=null && roles.isRoleAvailable(RoleManager.ROLE_HOME))
                put(CoreProCapabilities.Key.HOME_ROLE,
                    if(roles.isRoleHeld(RoleManager.ROLE_HOME))CoreProCapabilities.Status.AVAILABLE else CoreProCapabilities.Status.REQUIRES_CONSENT,
                    "HOME role: must be explicitly selected by the user")
        }catch(_:RuntimeException){}
        try {
            put(CoreProCapabilities.Key.PACKAGE_INSTALL_REQUEST,
                if(pm.canRequestPackageInstalls())CoreProCapabilities.Status.AVAILABLE else CoreProCapabilities.Status.REQUIRES_CONSENT,
                "APK install requests; unattended installation is NEVER guaranteed")
        }catch(_:RuntimeException){}
        try {
            val granted=Build.VERSION.SDK_INT<33 ||
                context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED
            put(CoreProCapabilities.Key.NOTIFICATION_PERMISSION,if(granted)CoreProCapabilities.Status.AVAILABLE else CoreProCapabilities.Status.REQUIRES_CONSENT,
                "Notification permission is controlled by Android and the user")
        }catch(_:RuntimeException){}
        try {
            val requested=pm.getPackageInfo(context.packageName,PackageManager.GET_PERMISSIONS).requestedPermissions
            val declared=requested?.contains(Manifest.permission.PACKAGE_USAGE_STATS)==true
            val ops=context.getSystemService(AppOpsManager::class.java)
            if(!declared)put(CoreProCapabilities.Key.USAGE_ACCESS,CoreProCapabilities.Status.RESTRICTED,"PACKAGE_USAGE_STATS not declared in this APK")
            else if(ops!=null) {
                val mode=ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,Process.myUid(),context.packageName)
                put(CoreProCapabilities.Key.USAGE_ACCESS,if(mode==AppOpsManager.MODE_ALLOWED)CoreProCapabilities.Status.AVAILABLE else CoreProCapabilities.Status.REQUIRES_CONSENT,
                    "Special access requires explicit user consent")
            }
        }catch(_:RuntimeException){}catch(_:PackageManager.NameNotFoundException){}
        try {
            put(CoreProCapabilities.Key.VULKAN_ADVERTISED,
                if(pm.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_LEVEL))CoreProCapabilities.Status.AVAILABLE else CoreProCapabilities.Status.UNKNOWN,
                "Android feature advertisement only; real Vulkan/swapchain probe is separate")
            put(CoreProCapabilities.Key.PICTURE_IN_PICTURE,
                if(pm.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE))CoreProCapabilities.Status.AVAILABLE else CoreProCapabilities.Status.UNKNOWN,
                "Device feature only; Activity and media lifecycle still matter")
        }catch(_:RuntimeException){}
        try {
            val picker=Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
            put(CoreProCapabilities.Key.DOCUMENT_TREE_PICKER,if(picker.resolveActivity(pm)!=null)CoreProCapabilities.Status.AVAILABLE else CoreProCapabilities.Status.UNKNOWN,
                "SAF document tree provider; user must choose and grant each folder")
        }catch(_:RuntimeException){}
        put(CoreProCapabilities.Key.BACKGROUND_ACTIVITY_LAUNCH,CoreProCapabilities.Status.RESTRICTED,
            "Android restricts automatic Activity launches from the background")
        put(CoreProCapabilities.Key.PRIVILEGED_GPU_CONTROL,CoreProCapabilities.Status.RESTRICTED,
            "Root or privileged vendor/system permissions are not available to normal apps")
        return result
    }
}
