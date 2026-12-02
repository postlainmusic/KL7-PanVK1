package com.postlain.kl7gpusystem

import android.app.ActivityManager
import android.app.Application
import android.app.ApplicationExitInfo
import android.content.Context
import android.content.res.loader.ResourcesLoader
import android.content.res.loader.ResourcesProvider
import android.os.Build
import android.os.ParcelFileDescriptor
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.Locale

/** Initializes diagnostics before native graphics libraries are loaded. */
class PostlainApplication : Application() {
    private var personalResources: ResourcesLoader? = null
    private var personalProvider: ResourcesProvider? = null

    override fun onCreate() {
        super.onCreate()
        com.postlain.kl7gpusystem.lingua.CoreModuleCatalog.install(
            object : com.postlain.kl7gpusystem.lingua.CoreModuleCatalog.Provider {
                override fun moduleVersion(c: Context, id: String): String =
                    PostlainModuleManager.moduleVersion(c, id)
                override fun dataModule(c: Context, id: String): org.json.JSONObject =
                    PostlainModuleManager.dataModule(c, id) ?: org.json.JSONObject()
            }
        )
        PostlainLogger.initialize(this)
        val currentProcess = getProcessName()
        if (currentProcess == "$packageName:game") installPersonalResources()
        previousProcessExits()
        val isRuntime = currentProcess.endsWith(":postlain_runtime") || currentProcess.endsWith(":game")
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                PostlainLogger.fatal(if (isRuntime) "runtime" else "launcher", "UNCAUGHT_EXCEPTION", error)
            } catch (_: Throwable) { }
            if (previous != null) previous.uncaughtException(thread, error)
            else android.os.Process.killProcess(android.os.Process.myPid())
        }
    }

    private fun installPersonalResources() {
        if (Build.VERSION.SDK_INT < 30) return
        val apk = File(noBackupFilesDir, "runtime-import/gtav-personal.apk")
        if (!apk.isFile || apk.canWrite()) return
        try {
            ParcelFileDescriptor.open(apk, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
                val provider = ResourcesProvider.loadFromApk(descriptor)
                val loader = ResourcesLoader().apply { addProvider(provider) }
                resources.addLoaders(loader)
                personalProvider = provider
                personalResources = loader
                PostlainLogger.info("runtime", "ORIGINAL_ASSETS_LOADED", "Original personal APK resource provider attached")
            }
        } catch (failure: Exception) {
            PostlainLogger.error("runtime", "ORIGINAL_ASSETS_FAILED", failure)
        }
    }

    private fun previousProcessExits() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        try {
            val manager = getSystemService(ActivityManager::class.java) ?: return
            val prefs = getSharedPreferences("postlain_exit_records", MODE_PRIVATE)
            val last = prefs.getLong("last", 0L)
            var latest = last
            val history = manager.getHistoricalProcessExitReasons(packageName, 0, 12)
            for (item in history.asReversed()) {
                if (item.timestamp <= last) continue
                latest = maxOf(latest, item.timestamp)
                val reason = item.reason
                if (reason == ApplicationExitInfo.REASON_CRASH ||
                    reason == ApplicationExitInfo.REASON_CRASH_NATIVE ||
                    reason == ApplicationExitInfo.REASON_ANR ||
                    reason == ApplicationExitInfo.REASON_LOW_MEMORY) {
                    val proc = item.processName
                    val component = if (proc.endsWith(":game") || proc.endsWith(":postlain_runtime")) "runtime" else "launcher"
                    PostlainLogger.warn(component, "PREVIOUS_PROCESS_EXIT",
                        "Android reason=$reason importance=${item.importance} timestamp=${item.timestamp}")
                    if (reason == ApplicationExitInfo.REASON_CRASH_NATIVE) collectNativeTombstone(item, component)
                }
            }
            if (latest > last) prefs.edit().putLong("last", latest).apply()
        } catch (error: RuntimeException) {
            PostlainLogger.error("launcher", "EXIT_INFO_FAILED", error)
        }
    }

    /** Keep private crash traces bounded; diagnostics transmit only safe fingerprints. */
    private fun collectNativeTombstone(item: ApplicationExitInfo, component: String) {
        try {
            val input = item.traceInputStream
            if (input == null) {
                PostlainLogger.warn(component, "NATIVE_TOMBSTONE_UNAVAILABLE", "Android did not supply a crash trace")
                return
            }
            input.use { stream ->
                val directory = File(filesDir, "postlain-diagnostics/tombstones")
                if (!directory.isDirectory && !directory.mkdirs()) return
                val file = File(directory, "crash-${item.timestamp}-${item.pid}.bin")
                val digest = MessageDigest.getInstance("SHA-256")
                var size = 0L
                var truncated = false
                FileOutputStream(file).use { output ->
                    val chunk = ByteArray(8192)
                    while (true) {
                        val count = stream.read(chunk)
                        if (count < 0) break
                        val allowed = minOf(count.toLong(), 256L * 1024 - size).toInt()
                        if (allowed > 0) {
                            output.write(chunk, 0, allowed)
                            digest.update(chunk, 0, allowed)
                            size += allowed
                        }
                        if (allowed < count) { truncated = true; break }
                    }
                }
                val sha = digest.digest().joinToString("") { String.format(Locale.ROOT, "%02x", it.toInt() and 0xff) }
                PostlainLogger.warn(component, "NATIVE_TOMBSTONE_CAPTURED",
                    "Private Android trace bytes=$size sha256=$sha truncated=$truncated pid=${item.pid}")
            }
        } catch (error: Exception) {
            PostlainLogger.error(component, "NATIVE_TOMBSTONE_FAILED", error)
        }
    }
}
