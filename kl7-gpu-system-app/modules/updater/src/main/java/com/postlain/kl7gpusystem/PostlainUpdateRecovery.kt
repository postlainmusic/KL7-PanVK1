package com.postlain.kl7gpusystem

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log

/** Recovery after Android APK replacement. Never forces prohibited background activity launch. */
class PostlainUpdateRecovery : BroadcastReceiver() {
    companion object {
        private const val TAG = "POSTLAIN_RESTART"
        private const val PREF = "postlain_ota"
        private const val CHANNEL = "postlain-update-complete"
        private const val NOTIFICATION = 7316

        private fun prefs(context: Context) = context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        private fun installedCode(context: Context): Int = try {
            context.packageManager.getPackageInfo(context.packageName, 0).longVersionCode.toInt()
        } catch (_: Exception) { -1 }

        @JvmStatic fun prepare(context: Context, current: Int, target: Int) {
            if (target <= current) return
            prefs(context).edit().putInt("restart_expected_code", target)
                .putInt("restart_from_code", current)
                .putLong("restart_install_started", System.currentTimeMillis())
                .putString("restart_state", "INSTALL_SENT").commit()
            Log.i(TAG, "stage=INSTALL_SENT from=$current target=$target")
        }

        @JvmStatic fun installerReportedSuccess(context: Context) {
            prefs(context).edit().putString("restart_state", "INSTALLER_SUCCESS").apply()
        }

        private fun notifyReady(context: Context, version: Int) {
            try {
                val manager = context.getSystemService(NotificationManager::class.java) ?: return
                if (Build.VERSION.SDK_INT >= 33 &&
                    context.checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED) return
                if (!manager.areNotificationsEnabled()) return
                if (Build.VERSION.SDK_INT >= 26)
                    manager.createNotificationChannel(NotificationChannel(CHANNEL, "POSTLAIN updates", NotificationManager.IMPORTANCE_DEFAULT))
                val open = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return
                open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                val tap = PendingIntent.getActivity(context, 0, open,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                val note = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(context, CHANNEL)
                    else Notification.Builder(context)
                note.setSmallIcon(context.applicationInfo.icon).setContentTitle("POSTLAIN updated")
                    .setContentText("Build $version installed. Open POSTLAIN Console.")
                    .setContentIntent(tap).setAutoCancel(true).setCategory(Notification.CATEGORY_STATUS)
                manager.notify(NOTIFICATION, note.build())
            } catch (error: RuntimeException) {
                Log.w(TAG, "update notification unavailable", error)
            }
        }

        @JvmStatic fun recoveredInForeground(activity: Activity) {
            val store = prefs(activity)
            val installed = installedCode(activity)
            val expected = store.getInt("restart_expected_code", 0)
            val replacing = expected > 0 && installed >= expected
            val seen = store.getInt("last_seen_installed_code", 0)
            if (installed <= 0) return
            if (!replacing) {
                if (seen > 0 && installed > seen)
                    PostlainUpdateNotice.recordApk(activity, seen, installed, "", "APK updated externally or through Android.")
                store.edit().putInt("last_seen_installed_code", installed).apply()
                PostlainUpdateNotice.showPending(activity)
                return
            }
            if (store.getBoolean("restart_acknowledged", false) &&
                store.getInt("restart_ack_code", 0) == installed) {
                store.edit().putInt("last_seen_installed_code", installed).apply()
                PostlainUpdateNotice.showPending(activity)
                return
            }
            PostlainUpdateNotice.recordApk(activity, store.getInt("restart_from_code", 0), installed,
                store.getString("pending_version", "") ?: "", store.getString("pending_changelog", "") ?: "")
            store.edit().putInt("restart_ack_code", installed).putBoolean("restart_acknowledged", true)
                .putString("restart_state", "RELAUNCHED").putString("state", "RESTART_CONFIRMED")
                .putInt("last_seen_installed_code", installed)
                .remove("restart_expected_code").remove("restart_from_code").apply()
            activity.getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION)
            Log.i(TAG, "stage=RELAUNCHED version=$installed")
            PostlainUpdateNotice.showPending(activity)
        }
    }

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val code = installedCode(context)
        if (code < 1) return
        val store = prefs(context)
        val expected = store.getInt("restart_expected_code", 0)
        val matching = expected > 0 && code >= expected
        store.edit().putInt("last_replaced_code", code).putLong("last_replaced_at", System.currentTimeMillis())
            .putString("restart_state", if (matching) "REPLACED_AWAITING_LAUNCH" else "PACKAGE_REPLACED")
            .putString("state", if (matching) "RESTART_PENDING" else "UP_TO_DATE").commit()
        Log.i(TAG, "stage=PACKAGE_REPLACED version=$code expected=$expected ota=$matching")
        if (matching) notifyReady(context, code)
    }
}
