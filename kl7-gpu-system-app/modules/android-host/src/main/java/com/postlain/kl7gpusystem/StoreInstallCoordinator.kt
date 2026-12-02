package com.postlain.kl7gpusystem

import android.app.ActivityOptions
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.LauncherApps
import android.graphics.Rect
import android.net.Uri
import android.os.Process
import android.os.UserHandle
import android.util.Log

/** Play Store handoff for unrooted devices, never a silent installation mechanism. */
internal class StoreInstallCoordinator(private val host: ConsoleHost) {
    companion object {
        private const val TAG = "PostlainStore"
        private const val KEY_PACKAGE = "pendingInstallPackageName"
        private const val KEY_FOCUS = "pendingInstallFocusPackageName"
        private const val KEY_VISITED = "pendingInstallStoreVisited"
        private const val KEY_ADDED = "pendingInstallPackageAdded"
    }

    private val preferences: SharedPreferences = host.getSharedPreferences("postlain_console", Context.MODE_PRIVATE)
    private var launcherApps: LauncherApps? = null
    private var callback: LauncherApps.Callback? = null

    fun register() {
        try {
            val service = host.getSystemService(Context.LAUNCHER_APPS_SERVICE) as? LauncherApps ?: return
            launcherApps = service
            val listener = object : LauncherApps.Callback() {
                override fun onPackageAdded(packageName: String, user: UserHandle) {
                    if (Process.myUserHandle() == user) host.runOnUiThread { packageChanged(packageName, true) }
                }
                override fun onPackageRemoved(packageName: String, user: UserHandle) {
                    if (Process.myUserHandle() == user) host.runOnUiThread { packageChanged(packageName, false) }
                }
                override fun onPackageChanged(packageName: String, user: UserHandle) {
                    if (Process.myUserHandle() == user) host.runOnUiThread { packageChanged(packageName, false) }
                }
                override fun onPackagesAvailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) {
                    host.runOnUiThread { refresh() }
                }
                override fun onPackagesUnavailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) {
                    host.runOnUiThread { refresh() }
                }
            }
            service.registerCallback(listener)
            callback = listener
        } catch (error: RuntimeException) {
            Log.w(TAG, "LauncherApps callback unavailable; onResume fallback remains active", error)
            callback = null
        }
    }

    fun dispose() {
        val service = launcherApps
        val listener = callback
        if (service != null && listener != null) try { service.unregisterCallback(listener) }
            catch (_: RuntimeException) { }
        launcherApps = null
        callback = null
    }

    fun hasPending(): Boolean = !preferences.getString(KEY_PACKAGE, "").isNullOrEmpty()

    fun openStore(packageName: String?) {
        if (packageName.isNullOrEmpty()) return
        preferences.edit().putString(KEY_PACKAGE, packageName).putString(KEY_FOCUS, packageName)
            .putBoolean(KEY_VISITED, false).putBoolean(KEY_ADDED, false).apply()
        val store = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$packageName")).apply {
            setPackage("com.android.vending")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            if (!tryWindowedStore(store)) host.startActivity(store)
            return
        } catch (_: ActivityNotFoundException) { } catch (_: SecurityException) { }
        try {
            val web = Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$packageName"))
            web.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            host.startActivity(web)
        } catch (_: ActivityNotFoundException) {
            unavailable()
        } catch (_: SecurityException) {
            unavailable()
        }
    }

    private fun unavailable() {
        clear()
        host.showInfo("GOOGLE PLAY UNAVAILABLE", "No compatible Google Play or browser app is available.")
    }

    private fun tryWindowedStore(store: Intent): Boolean {
        if (!host.packageManager.hasSystemFeature("android.software.freeform_window_management")) {
            Log.i(TAG, "Freeform not advertised; using regular Play Store handoff")
            return false
        }
        return try {
            val screen = Rect()
            host.window.decorView.getWindowVisibleDisplayFrame(screen)
            if (screen.width() < 320 || screen.height() < 240) return false
            val margin = maxOf(12, screen.width() / 40)
            val width = minOf(screen.width() - 2 * margin, maxOf(screen.height() * 3 / 4, screen.width() * 42 / 100))
            val bounds = Rect(screen.right - margin - width, screen.top + margin, screen.right - margin, screen.bottom - margin)
            host.startActivity(store, ActivityOptions.makeBasic().setLaunchBounds(bounds).toBundle())
            Log.i(TAG, "Requested bounded Play Store launch; system determines actual window mode")
            true
        } catch (error: RuntimeException) {
            Log.w(TAG, "Bounded launch unavailable; falling back", error)
            false
        }
    }

    fun onPause() {
        if (hasPending()) preferences.edit().putBoolean(KEY_VISITED, true).apply()
    }
    fun onResume() { refresh(); reconcileAfterReturn() }
    fun afterConsoleReady() {
        if (hasPending()) { refresh(); reconcileAfterReturn() }
    }

    private fun packageChanged(pkg: String?, added: Boolean) {
        if (pkg == null) return
        if (added && pkg == preferences.getString(KEY_PACKAGE, ""))
            preferences.edit().putBoolean(KEY_ADDED, true).apply()
        refresh()
        if (added && pkg == preferences.getString(KEY_PACKAGE, ""))
            host.handler.postDelayed({ if (matchingInstalledLauncher(pkg).isNotEmpty()) finishReturn(pkg) }, 450L)
    }

    private fun refresh() {
        if (host.isFinishing || host.isDestroyed) return
        host.scanApps()
    }

    private fun reconcileAfterReturn() {
        val requested = preferences.getString(KEY_PACKAGE, "") ?: ""
        if (requested.isEmpty() || !preferences.getBoolean(KEY_VISITED, false) || host.stage == null) return
        val added = preferences.getBoolean(KEY_ADDED, false)
        val matched = matchingInstalledLauncher(requested)
        if (matched.isEmpty() && added) {
            host.handler.postDelayed({ finishReturn(requested) }, 450L)
            return
        }
        finishReturn(requested)
    }

    private fun matchingInstalledLauncher(requested: String): String {
        for (info in host.apps) {
            val current = info.activityInfo?.packageName ?: continue
            if (requested == current) return current
            if (requested == "com.fplay.activity" && current == "net.fptplay.ottbox") return current
            if (requested == "vieon.phim.tv" && current == "com.vieon.tv") return current
        }
        return if (host.packageManager.getLaunchIntentForPackage(requested) != null) requested else ""
    }

    private fun finishReturn(expected: String) {
        if (host.isFinishing || host.isDestroyed || expected != preferences.getString(KEY_PACKAGE, "")) return
        host.scanApps()
        val actual = matchingInstalledLauncher(expected)
        if (actual.isNotEmpty()) {
            if (host.selectedPackages.add(actual)) host.persistSelectedApps()
            Log.i(TAG, "Store install completed: $actual")
        } else Log.i(TAG, "Store visit ended without installing $expected")
        clear()
    }

    private fun clear() {
        preferences.edit().remove(KEY_PACKAGE).remove(KEY_FOCUS).remove(KEY_VISITED).remove(KEY_ADDED).apply()
    }
}
