package com.postlain.kl7gpusystem

import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.UriPermission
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
import java.nio.file.Files
import java.nio.charset.StandardCharsets
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors


class PostlainStorage {
private constructor() {}
companion object {
public val REQUEST: Int = 4923
public val NAME: String = "POSTLAIN_LAUNCHER"
private val TAG: String = "PostlainStorage"
private @JvmField val CHILDREN: Array<String> = {
        "Analyzer","Artwork","Backups","Cache","Cinema","Config","Drivers",
        "Languages","Logs","Manifests","Media","Mods","Modules","Music",
        "Profiles","Runtimes","Saves","Screenshots","Themes","Updates"
    }
private val SCHEMA_MARKER: String = ".postlain-storage-v2"
private @JvmField val WORKER: ExecutorService = Executors.newSingleThreadExecutor(r->{
        Thread t=Thread(r,"Postlain-Storage");
        t.setDaemon(true);
        return t;
    })
@JvmStatic private fun prefs(c: Context): SharedPreferences {
        return c.getSharedPreferences("postlain_storage",Context.MODE_PRIVATE)

    }
@JvmStatic public fun publicPath(): File {
        return File(Environment.getExternalStorageDirectory(),NAME)

    }
@JvmStatic public fun hasAllFilesAccess(): Boolean {
        return Build.VERSION.SDK_INT>=Build.VERSION_CODES.R &&
            Environment.isExternalStorageManager()

    }
@JvmStatic public fun publicDataPath(): File {
        return File(publicPath(),"launcherdata")

    }
@JvmStatic private fun inside(file: File, parent: File): Boolean {
        var base: String = parent.getCanonicalPath()+File.separator

        return file.getCanonicalPath().startsWith(base)

    }
@JvmStatic private fun removeOld(entry: File, root: File, games: File): Unit {
        if(!inside(entry,root))throw IOException("Storage deletion escaped POSTLAIN root")

        var gamePath: String = games.getCanonicalPath()

        var current: String = entry.getCanonicalPath()

        if(current.equals(gamePath)||current.startsWith(gamePath+File.separator))
            throw IOException("Protected Games path encountered")

        if(Files.isSymbolicLink(entry.toPath()))throw IOException("Symbolic link cannot be migrated")

        if(entry.isDirectory()){
            var files: Array<File> = entry.listFiles()

            if(files==null)throw IOException("Directory cannot be listed: "+entry.getName())

            for (child in files)removeOld(child,root,games)

        }
        if(!entry.delete())throw IOException("Cannot delete legacy entry: "+entry.getName())

    }
@JvmStatic private fun migrateSharedStorage(root: File): Boolean {
        var data: File = File(root,"launcherdata")

        var marker: File = File(data,SCHEMA_MARKER)

        if(marker.isFile())return true

        try{
            var games: File = File(root,"Games")

            if(Files.isSymbolicLink(root.toPath())||Files.isSymbolicLink(games.toPath())||
               Files.isSymbolicLink(data.toPath()))
                throw IOException("Unsafe storage link")

            if(!root.getCanonicalPath().equals(publicPath().getCanonicalPath()))
                throw IOException("Unexpected POSTLAIN root")

            if(!games.exists()&&!games.mkdirs())throw IOException("Cannot create protected Games")

            if(!games.isDirectory())throw IOException("Games is not a directory")

            var entries: Array<File> = root.listFiles()

            if(entries==null)throw IOException("Cannot enumerate POSTLAIN root")

            for (entry in entries){
                if("Games".equals(entry.getName())||"launcherdata".equals(entry.getName()))continue

                removeOld(entry,root,games)

            }
            if(data.exists()&&!data.isDirectory())throw IOException("launcherdata is not a directory")

            if(!data.exists()&&!data.mkdirs())throw IOException("Cannot create launcherdata")

            var old: Array<File> = data.listFiles()

            if(old==null)throw IOException("Cannot inspect launcherdata")

            for (entry in old)removeOld(entry,root,games)

            try { val out = FileOutputStream(marker)
 
                out.write("storage=2\nprotected=Games\n".getBytes(StandardCharsets.UTF_8))

                out.getFD().sync()

            }
            Log.i(TAG,"Storage schema v2 migrated; Games preserved")

            return true

        }catch (failure: Exception){
            Log.e(TAG,"Storage migration stopped without touching Games",failure)

            return false

        }
    }
@JvmStatic private fun ensurePublicFolders(): Boolean {
        if(!hasAllFilesAccess())return false

        if(!Environment.MEDIA_MOUNTED.equals(Environment.getExternalStorageState())){
            Log.w(TAG,"Shared storage is not mounted for writing")

            return false

        }
        var directory: File = publicPath()

        if(!(directory.isDirectory()||directory.mkdirs())||!directory.canWrite()){
            Log.w(TAG,"Unable to create writable root "+directory.getAbsolutePath())

            return false

        }
        if(!migrateSharedStorage(directory))return false

        var data: File = publicDataPath()

        if(!(data.isDirectory()||data.mkdirs())||!data.canWrite())return false

        var complete: Boolean = true

        for (child in CHILDREN){
            var folder: File = File(data,child)

            if(!(folder.isDirectory()||folder.mkdirs())||!folder.canWrite()){
                Log.w(TAG,"Unable to create writable directory "+folder.getAbsolutePath())

                complete=false

            }
        }
        return complete

    }
@JvmStatic private fun legacyRoot(c: Context): DocumentFile {
        var stored: String = prefs(c).getString("uri","")

        if(stored.isEmpty())return null

        try{
            var uri: Uri = Uri.parse(stored)

            var allowed: Boolean = false

            for (grant in c.getContentResolver().getPersistedUriPermissions()){
                if(uri.equals(grant.getUri())&&grant.isReadPermission()&&grant.isWritePermission()){
                    allowed=true

                    break

                }
            }
            if(!allowed)return null

            var root: DocumentFile = DocumentFile.fromTreeUri(c,uri)

            return root!=null&&(if (root.isDirectory()&&root.canWrite()) root else null)

        }catch (error: RuntimeException){
            Log.w(TAG,"Previously selected storage folder is inaccessible",error)

            return null

        }
    }
@JvmStatic public fun root(c: Context): DocumentFile {
        if(hasAllFilesAccess()){
            var directory: File = publicPath()

            return (if (directory.isDirectory()&&directory.canWrite()) DocumentFile.fromFile(directory) else null)

        }
        return legacyRoot(c)

    }
@JvmStatic public fun ready(c: Context): Boolean {return root(c)!=null
}
@JvmStatic public fun status(c: Context): String {
        if(hasAllFilesAccess()){
            return ready(c)?publicPath().getAbsolutePath()+" · connected":
                publicPath().getAbsolutePath()+" · setup required"

        }
        return (if (legacyRoot(c)!=null) "POSTLAIN_LAUNCHER · folder access connected" else "POSTLAIN_LAUNCHER · storage access required")

    }
@JvmStatic private fun ensureLegacyFolders(c: Context): Unit {
        var directory: DocumentFile = legacyRoot(c)

        if(directory==null)return

        var games: DocumentFile = directory.findFile("Games")

        if(games==null)directory.createDirectory("Games")

        else if(!games.isDirectory())return

        var data: DocumentFile = directory.findFile("launcherdata")

        if(data==null)data=directory.createDirectory("launcherdata")

        if(data==null||!data.isDirectory())return

        for (child in CHILDREN){
            var existing: DocumentFile = data.findFile(child)

            if(existing==null){
                if(data.createDirectory(child)==null)Log.w(TAG,"Failed to create "+child)

            }else if(!existing.isDirectory()){
                Log.w(TAG,"Cannot use "+child+" because a file already exists")

            }
        }
    }
@JvmStatic public fun ensure(c: Context): Unit {
        if(hasAllFilesAccess()){
            ensurePublicFolders()

        }else{
            ensureLegacyFolders(c)

        }
    }
@JvmStatic private fun ensureAsync(c: Context, showFeedback: Boolean): Unit {
        var app: Context = c.getApplicationContext()

        WORKER.execute({
            var success: Boolean = hasAllFilesAccess()?ensurePublicFolders():false

            if(!hasAllFilesAccess()){
                ensureLegacyFolders(app)

                success=legacyRoot(app)!=null

            }
            val var ready: Boolean = success

            if(showFeedback&&c is Activity){
                var a: Activity = (c as Activity)

                a.runOnUiThread({
                    if(a.isFinishing()||a.isDestroyed())return

                    Toast.makeText(a,ready?"POSTLAIN storage ready":
                        "POSTLAIN storage setup incomplete",Toast.LENGTH_LONG).show()

                })

            }
        })

    }
@JvmStatic public fun folder(c: Context, name: String): DocumentFile {
        var games: Boolean = "Games".equals(name),known=games

        for (child in CHILDREN)if(child.equals(name)){known=true
break
}
        if(!known)return null

        if(hasAllFilesAccess()){
            if(!ensurePublicFolders())return null

            var file: File = games?File(publicPath(),"Games"):File(publicDataPath(),name)

            return file.isDirectory()?DocumentFile.fromFile(file):null

        }
        var directory: DocumentFile = legacyRoot(c)

        if(directory==null)return null

        if(!games){
            directory=directory.findFile("launcherdata")

            if(directory==null||!directory.isDirectory())return null

        }
        var existing: DocumentFile = directory.findFile(name)

        if(existing!=null)return existing.isDirectory()?existing:null

        return directory.createDirectory(name)

    }
@JvmStatic private fun requestTree(a: Activity): Unit {
        var intent: Intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)

        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|
            Intent.FLAG_GRANT_WRITE_URI_PERMISSION|
            Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)

        try{
            a.startActivityForResult(intent,REQUEST)

        }catch (error: Exception){
            Toast.makeText(a,"Android storage picker is unavailable",Toast.LENGTH_LONG).show()

        }
    }
@JvmStatic public fun request(a: Activity): Unit {
        prefs(a).edit().putBoolean("all_files_prompted_v1",true).apply()

        if(hasAllFilesAccess()){
            ensureAsync(a,true)

            return

        }
        if(Build.VERSION.SDK_INT>=Build.VERSION_CODES.R){
            var applicationSettings: Intent = Intent(
                Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                Uri.parse("package:"+a.getPackageName()))

            try{
                a.startActivity(applicationSettings)

                prefs(a).edit().putBoolean("all_files_request_pending",true).apply()

                return

            }catch (error: Exception){
                Log.w(TAG,"App-specific all-files settings unavailable",error)

            }
            try{
                a.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))

                prefs(a).edit().putBoolean("all_files_request_pending",true).apply()

                return

            }catch (error: Exception){
                Log.w(TAG,"System all-files settings unavailable",error)

            }
        }
        requestTree(a)

    }
@JvmStatic public fun firstRun(a: Activity): Unit {
        if(hasAllFilesAccess()){
            ensureAsync(a,false)

            return

        }
        if(legacyRoot(a)!=null)ensureAsync(a,false)

        if(prefs(a).getBoolean("all_files_prompted_v1",false))return

        AlertDialog.Builder(a)
            .setTitle("POSTLAIN STORAGE")
            .setMessage("POSTLAIN needs Android's All files access permission to automatically create /storage/emulated/0/POSTLAIN_LAUNCHER/ and its folders. Grant it once in Android Settings. You can skip this and use the folder picker instead.")
            .setPositiveButton("Open settings",(dialog,which)->request(a))
            .setNeutralButton("Choose folder",{ dialog,which ->
                prefs(a).edit().putBoolean("all_files_prompted_v1",true).apply()

                requestTree(a)

            })
            .setNegativeButton("Later",(dialog,which)->
                prefs(a).edit().putBoolean("all_files_prompted_v1",true).apply())
            .show()

    }
@JvmStatic public fun onResume(c: Context): Unit {
        PostlainLogger.syncPublic()

        if(hasAllFilesAccess()){
            var feedback: Boolean = prefs(c).getBoolean("all_files_request_pending",false)

            if(feedback)prefs(c).edit().putBoolean("all_files_request_pending",false).apply()

            ensureAsync(c,feedback)

        }else if(legacyRoot(c)!=null){
            ensureAsync(c,false)

        }else if(prefs(c).getBoolean("all_files_request_pending",false)){
            prefs(c).edit().putBoolean("all_files_request_pending",false).apply()

        }
    }
@JvmStatic public fun result(a: Activity, code: Int, result: Int, data: Intent): Boolean {
        if(code!=REQUEST)return false

        if(result!=Activity.RESULT_OK||data==null||data.getData()==null)return true

        var uri: Uri = data.getData()

        var flags: Int =data.getFlags()&
            (Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION)

        if((flags&Intent.FLAG_GRANT_READ_URI_PERMISSION)==0||
            (flags&Intent.FLAG_GRANT_WRITE_URI_PERMISSION)==0){
            Toast.makeText(a,"Folder needs read and write access",Toast.LENGTH_LONG).show()

            return true

        }
        try{
            a.getContentResolver().takePersistableUriPermission(uri,flags)

            var folder: DocumentFile = DocumentFile.fromTreeUri(a,uri)

            if(folder==null||!NAME.equals(folder.getName())||!folder.canWrite()){
                a.getContentResolver().releasePersistableUriPermission(uri,flags)

                Toast.makeText(a,"Select an existing POSTLAIN_LAUNCHER folder",Toast.LENGTH_LONG).show()

                return true

            }
            prefs(a).edit().putString("uri",uri.toString()).apply()

            ensureAsync(a,true)

        }catch (error: RuntimeException){
            Log.w(TAG,"Folder permission could not be stored",error)

            Toast.makeText(a,"Storage access failed",Toast.LENGTH_LONG).show()

        }
        return true

    }
}

}

