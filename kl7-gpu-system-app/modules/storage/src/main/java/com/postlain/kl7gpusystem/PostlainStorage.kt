package com.postlain.kl7gpusystem

import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.documentfile.provider.DocumentFile
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.util.concurrent.Executors

/** Non-root storage adapter. Protects Games and rejects unsafe symbolic links. */
object PostlainStorage {
    const val REQUEST = 4923
    const val NAME = "POSTLAIN_LAUNCHER"

    private const val TAG = "PostlainStorage"
    private const val SCHEMA_MARKER = ".postlain-storage-v2"
    private val CHILDREN = arrayOf(
        "Analyzer", "Artwork", "Backups", "Cache", "Config", "Drivers",
        "Languages", "Logs", "Manifests", "Media", "Mods", "Modules", "Music",
        "Profiles", "Runtimes", "Saves", "Screenshots", "Themes", "Updates"
    )
    private val WORKER = Executors.newSingleThreadExecutor { task ->
        Thread(task, "Postlain-Storage").apply { isDaemon = true }
    }

    private fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences("postlain_storage", Context.MODE_PRIVATE)

    @JvmStatic fun publicPath(): File = File(Environment.getExternalStorageDirectory(), NAME)
    @JvmStatic fun publicDataPath(): File = File(publicPath(), "launcherdata")

    @JvmStatic fun hasAllFilesAccess(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && Environment.isExternalStorageManager()

    @Throws(IOException::class)
    private fun inside(file: File, parent: File): Boolean =
        file.canonicalPath.startsWith(parent.canonicalPath + File.separator)

    @Throws(IOException::class)
    private fun removeOld(entry: File, root: File, games: File) {
        if (!inside(entry, root)) throw IOException("Storage deletion escaped POSTLAIN root")
        val gamePath = games.canonicalPath
        val current = entry.canonicalPath
        if (current == gamePath || current.startsWith(gamePath + File.separator))
            throw IOException("Protected Games path encountered")
        if (Files.isSymbolicLink(entry.toPath()))
            throw IOException("Symbolic link cannot be migrated")
        if (entry.isDirectory) {
            val files = entry.listFiles() ?: throw IOException("Directory cannot be listed: " + entry.name)
            for (child in files) removeOld(child, root, games)
        }
        if (!entry.delete()) throw IOException("Cannot delete legacy entry: " + entry.name)
    }

    private fun migrateSharedStorage(root: File): Boolean {
        val data = File(root, "launcherdata")
        val marker = File(data, SCHEMA_MARKER)
        if (marker.isFile) return true
        return try {
            val games = File(root, "Games")
            if (Files.isSymbolicLink(root.toPath()) || Files.isSymbolicLink(games.toPath()) ||
                Files.isSymbolicLink(data.toPath())) throw IOException("Unsafe storage link")
            if (root.canonicalPath != publicPath().canonicalPath)
                throw IOException("Unexpected POSTLAIN root")
            if (!games.exists() && !games.mkdirs())
                throw IOException("Cannot create protected Games")
            if (!games.isDirectory) throw IOException("Games is not a directory")
            val entries = root.listFiles() ?: throw IOException("Cannot enumerate POSTLAIN root")
            for (entry in entries) {
                if (entry.name == "Games" || entry.name == "launcherdata") continue
                removeOld(entry, root, games)
            }
            if (data.exists() && !data.isDirectory)
                throw IOException("launcherdata is not a directory")
            if (!data.exists() && !data.mkdirs())
                throw IOException("Cannot create launcherdata")
            val old = data.listFiles() ?: throw IOException("Cannot inspect launcherdata")
            for (entry in old) removeOld(entry, root, games)
            FileOutputStream(marker).use { output ->
                output.write("storage=2\nprotected=Games\n".toByteArray(StandardCharsets.UTF_8))
                output.fd.sync()
            }
            Log.i(TAG, "Storage schema v2 migrated; Games preserved")
            true
        } catch (failure: IOException) {
            Log.e(TAG, "Storage migration stopped without touching Games", failure)
            false
        } catch (failure: SecurityException) {
            Log.e(TAG, "Storage migration stopped without touching Games", failure)
            false
        }
    }

    private fun ensurePublicFolders(): Boolean {
        if (!hasAllFilesAccess()) return false
        if (Environment.getExternalStorageState() != Environment.MEDIA_MOUNTED) {
            Log.w(TAG, "Shared storage is not mounted for writing")
            return false
        }
        val directory = publicPath()
        if ((!directory.isDirectory && !directory.mkdirs()) || !directory.canWrite()) {
            Log.w(TAG, "Unable to create writable root " + directory.absolutePath)
            return false
        }
        if (!migrateSharedStorage(directory)) return false
        val data = publicDataPath()
        if ((!data.isDirectory && !data.mkdirs()) || !data.canWrite()) return false
        var complete = true
        for (child in CHILDREN) {
            val folder = File(data, child)
            if ((!folder.isDirectory && !folder.mkdirs()) || !folder.canWrite()) {
                Log.w(TAG, "Unable to create writable directory " + folder.absolutePath)
                complete = false
            }
        }
        return complete
    }

    private fun legacyRoot(context: Context): DocumentFile? {
        val stored = prefs(context).getString("uri", "") ?: ""
        if (stored.isEmpty()) return null
        return try {
            val uri = Uri.parse(stored)
            val allowed = context.contentResolver.persistedUriPermissions.any { grant ->
                uri == grant.uri && grant.isReadPermission && grant.isWritePermission
            }
            if (!allowed) return null
            val root = DocumentFile.fromTreeUri(context, uri)
            if (root != null && root.isDirectory && root.canWrite()) root else null
        } catch (error: RuntimeException) {
            Log.w(TAG, "Previously selected storage folder is inaccessible", error)
            null
        }
    }

    @JvmStatic fun root(context: Context): DocumentFile? {
        if (hasAllFilesAccess()) {
            val directory = publicPath()
            return if (directory.isDirectory && directory.canWrite()) DocumentFile.fromFile(directory) else null
        }
        return legacyRoot(context)
    }

    @JvmStatic fun ready(context: Context): Boolean = root(context) != null

    @JvmStatic fun status(context: Context): String {
        return if (hasAllFilesAccess()) {
            publicPath().absolutePath + if (ready(context)) " · connected" else " · setup required"
        } else {
            if (legacyRoot(context) != null) "POSTLAIN_LAUNCHER · folder access connected"
            else "POSTLAIN_LAUNCHER · storage access required"
        }
    }

    private fun ensureLegacyFolders(context: Context) {
        var directory = legacyRoot(context) ?: return
        val games = directory.findFile("Games")
        if (games == null) directory.createDirectory("Games")
        else if (!games.isDirectory) return
        var data = directory.findFile("launcherdata")
        if (data == null) data = directory.createDirectory("launcherdata")
        if (data == null || !data.isDirectory) return
        for (child in CHILDREN) {
            val existing = data.findFile(child)
            if (existing == null) {
                if (data.createDirectory(child) == null) Log.w(TAG, "Failed to create " + child)
            } else if (!existing.isDirectory) {
                Log.w(TAG, "Cannot use " + child + " because a file already exists")
            }
        }
    }

    @JvmStatic fun ensure(context: Context) {
        if (hasAllFilesAccess()) ensurePublicFolders() else ensureLegacyFolders(context)
    }

    private fun ensureAsync(context: Context, showFeedback: Boolean) {
        val app = context.applicationContext
        WORKER.execute {
            var success = if (hasAllFilesAccess()) ensurePublicFolders() else false
            if (!hasAllFilesAccess()) {
                ensureLegacyFolders(app)
                success = legacyRoot(app) != null
            }
            val ready = success
            if (showFeedback && context is Activity) {
                context.runOnUiThread {
                    if (context.isFinishing || context.isDestroyed) return@runOnUiThread
                    Toast.makeText(
                        context,
                        if (ready) "POSTLAIN storage ready" else "POSTLAIN storage setup incomplete",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    @JvmStatic fun folder(context: Context, name: String): DocumentFile? {
        val games = name == "Games"
        if (!games && name !in CHILDREN) return null
        if (hasAllFilesAccess()) {
            if (!ensurePublicFolders()) return null
            val file = if (games) File(publicPath(), "Games") else File(publicDataPath(), name)
            return if (file.isDirectory) DocumentFile.fromFile(file) else null
        }
        var directory = legacyRoot(context) ?: return null
        if (!games) {
            directory = directory.findFile("launcherdata") ?: return null
            if (!directory.isDirectory) return null
        }
        val existing = directory.findFile(name)
        if (existing != null) return if (existing.isDirectory) existing else null
        return directory.createDirectory(name)
    }

    private fun requestTree(activity: Activity) {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
        intent.addFlags(
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
        )
        try {
            activity.startActivityForResult(intent, REQUEST)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(activity, "Android storage picker is unavailable", Toast.LENGTH_LONG).show()
        } catch (_: SecurityException) {
            Toast.makeText(activity, "Android storage picker is unavailable", Toast.LENGTH_LONG).show()
        }
    }

    @JvmStatic fun request(activity: Activity) {
        prefs(activity).edit().putBoolean("all_files_prompted_v1", true).apply()
        if (hasAllFilesAccess()) {
            ensureAsync(activity, true)
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val applicationSettings = Intent(
                Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                Uri.parse("package:" + activity.packageName)
            )
            try {
                activity.startActivity(applicationSettings)
                prefs(activity).edit().putBoolean("all_files_request_pending", true).apply()
                return
            } catch (error: RuntimeException) {
                Log.w(TAG, "App-specific all-files settings unavailable", error)
            }
            try {
                activity.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
                prefs(activity).edit().putBoolean("all_files_request_pending", true).apply()
                return
            } catch (error: RuntimeException) {
                Log.w(TAG, "System all-files settings unavailable", error)
            }
        }
        requestTree(activity)
    }

    @JvmStatic fun firstRun(activity: Activity) {
        if (hasAllFilesAccess()) {
            ensureAsync(activity, false)
            return
        }
        if (legacyRoot(activity) != null) ensureAsync(activity, false)
        if (prefs(activity).getBoolean("all_files_prompted_v1", false)) return
        AlertDialog.Builder(activity)
            .setTitle("POSTLAIN STORAGE")
            .setMessage(
                "POSTLAIN needs Android's All files access permission to automatically create " +
                    "/storage/emulated/0/POSTLAIN_LAUNCHER/ and its folders. Grant it once in Android Settings. " +
                    "You can skip this and use the folder picker instead."
            )
            .setPositiveButton("Open settings") { _, _ -> request(activity) }
            .setNeutralButton("Choose folder") { _, _ ->
                prefs(activity).edit().putBoolean("all_files_prompted_v1", true).apply()
                requestTree(activity)
            }
            .setNegativeButton("Later") { _, _ ->
                prefs(activity).edit().putBoolean("all_files_prompted_v1", true).apply()
            }
            .show()
    }

    @JvmStatic fun onResume(context: Context) {
        PostlainLogger.syncPublic()
        if (hasAllFilesAccess()) {
            val feedback = prefs(context).getBoolean("all_files_request_pending", false)
            if (feedback) prefs(context).edit().putBoolean("all_files_request_pending", false).apply()
            ensureAsync(context, feedback)
        } else if (legacyRoot(context) != null) {
            ensureAsync(context, false)
        } else if (prefs(context).getBoolean("all_files_request_pending", false)) {
            prefs(context).edit().putBoolean("all_files_request_pending", false).apply()
        }
    }

    @JvmStatic fun result(activity: Activity, code: Int, result: Int, data: Intent?): Boolean {
        if (code != REQUEST) return false
        val uri = data?.data
        if (result != Activity.RESULT_OK || uri == null) return true
        val flags = data.flags and
            (Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        if ((flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) == 0 ||
            (flags and Intent.FLAG_GRANT_WRITE_URI_PERMISSION) == 0) {
            Toast.makeText(activity, "Folder needs read and write access", Toast.LENGTH_LONG).show()
            return true
        }
        try {
            activity.contentResolver.takePersistableUriPermission(uri, flags)
            val folder = DocumentFile.fromTreeUri(activity, uri)
            if (folder == null || folder.name != NAME || !folder.canWrite()) {
                activity.contentResolver.releasePersistableUriPermission(uri, flags)
                Toast.makeText(activity, "Select an existing POSTLAIN_LAUNCHER folder", Toast.LENGTH_LONG).show()
                return true
            }
            prefs(activity).edit().putString("uri", uri.toString()).apply()
            ensureAsync(activity, true)
        } catch (error: RuntimeException) {
            Log.w(TAG, "Folder permission could not be stored", error)
            Toast.makeText(activity, "Storage access failed", Toast.LENGTH_LONG).show()
        }
        return true
    }
}
