package com.postlain.kl7gpusystem.corepro;

import android.Manifest;
import android.app.AppOpsManager;
import android.app.role.RoleManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Process;
import java.util.EnumMap;
import java.util.Map;

import static com.postlain.kl7gpusystem.corepro.CoreProCapabilities.Key;
import static com.postlain.kl7gpusystem.corepro.CoreProCapabilities.Status;

/**
 * Read-only, best-effort system inspection. A capability is not an entitlement.
 * It cannot grant permissions, modify GPU clocks or evade Android restrictions.
 */
final class AndroidCapabilityProbe {
    private AndroidCapabilityProbe() {}

    static Map<Key, CoreProCapabilities.Entry> inspect(Context context) {
        EnumMap<Key, CoreProCapabilities.Entry> found = new EnumMap<>(Key.class);
        PackageManager pm = context.getPackageManager();

        try {
            RoleManager roles = context.getSystemService(RoleManager.class);
            if (roles != null && roles.isRoleAvailable(RoleManager.ROLE_HOME)) {
                put(found, Key.HOME_ROLE,
                        roles.isRoleHeld(RoleManager.ROLE_HOME) ? Status.AVAILABLE : Status.REQUIRES_CONSENT,
                        "HOME role: must be explicitly selected by the user");
            }
        } catch (RuntimeException ignored) {}

        try {
            put(found, Key.PACKAGE_INSTALL_REQUEST,
                    pm.canRequestPackageInstalls() ? Status.AVAILABLE : Status.REQUIRES_CONSENT,
                    "APK install requests; unattended installation is NEVER guaranteed");
        } catch (RuntimeException ignored) {}

        try {
            boolean granted = Build.VERSION.SDK_INT < 33
                    || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                        == PackageManager.PERMISSION_GRANTED;
            put(found, Key.NOTIFICATION_PERMISSION,
                    granted ? Status.AVAILABLE : Status.REQUIRES_CONSENT,
                    "Notification permission is controlled by Android and the user");
        } catch (RuntimeException ignored) {}

        try {
            android.content.pm.PackageInfo own = pm.getPackageInfo(context.getPackageName(),
                    PackageManager.GET_PERMISSIONS);
            boolean declared = false;
            if (own.requestedPermissions != null) {
                for (String permission : own.requestedPermissions) {
                    if (Manifest.permission.PACKAGE_USAGE_STATS.equals(permission)) {
                        declared = true; break;
                    }
                }
            }
            AppOpsManager ops = context.getSystemService(AppOpsManager.class);
            if (!declared) {
                put(found, Key.USAGE_ACCESS, Status.RESTRICTED,
                        "PACKAGE_USAGE_STATS not declared in this APK");
            } else if (ops != null) {
                int mode = ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,
                        Process.myUid(), context.getPackageName());
                put(found, Key.USAGE_ACCESS,
                        mode == AppOpsManager.MODE_ALLOWED ? Status.AVAILABLE : Status.REQUIRES_CONSENT,
                        "Special access requires explicit user consent");
            }
        } catch (RuntimeException | PackageManager.NameNotFoundException ignored) {}

        try {
            put(found, Key.VULKAN_ADVERTISED,
                    pm.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_LEVEL)
                            ? Status.AVAILABLE : Status.UNKNOWN,
                    "Android feature advertisement only; real Vulkan/swapchain probe is separate");
            put(found, Key.PICTURE_IN_PICTURE,
                    pm.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
                            ? Status.AVAILABLE : Status.UNKNOWN,
                    "Device feature only; Activity and media lifecycle still matter");
        } catch (RuntimeException ignored) {}

        try {
            Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
            put(found, Key.DOCUMENT_TREE_PICKER,
                    picker.resolveActivity(pm) != null ? Status.AVAILABLE : Status.UNKNOWN,
                    "SAF document tree provider; user must choose and grant each folder");
        } catch (RuntimeException ignored) {}

        put(found, Key.BACKGROUND_ACTIVITY_LAUNCH, Status.RESTRICTED,
                "Android restricts automatic Activity launches from the background");
        put(found, Key.PRIVILEGED_GPU_CONTROL, Status.RESTRICTED,
                "Root or privileged vendor/system permissions are not available to normal apps");
        return found;
    }

    private static void put(Map<Key, CoreProCapabilities.Entry> map, Key key, Status status,
                            String reason) {
        map.put(key, new CoreProCapabilities.Entry(key, status, reason));
    }
}
