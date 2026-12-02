package com.postlain.kl7gpusystem

import android.app.Activity
import android.app.AppComponentFactory
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.net.Uri
import android.util.Log
import dalvik.system.DexClassLoader
import java.io.File
import java.io.IOException

/**
 * Loads only the user's locally imported original game class.
 * Never bundles third-party game binaries or replaces game callbacks.
 */
class PostlainComponentFactory:AppComponentFactory() {
    private companion object {
        const val TAG="POSTLAIN_GAME_RUNTIME"
        const val ORIGINAL="com.thegwchr.fuzzy.GTAVNativeActivity"
        fun source(info:ApplicationInfo)=File(info.dataDir,"no_backup/runtime-import/gtav-personal.apk")
        fun libraries(info:ApplicationInfo)=File(info.dataDir,"no_backup/runtime-import/native")
        fun ready(info:ApplicationInfo):Boolean {
            val apk=source(info);val libs=libraries(info)
            return apk.isFile && apk.canRead() && !apk.canWrite() &&
                File(libs,"libngtr.so").isFile &&
                File(libs,"libgtav.so").isFile &&
                File(libs,"libfzvulkan.so").isFile
        }
        fun imported(parent:ClassLoader,info:ApplicationInfo):ClassLoader =
            DexClassLoader(source(info).absolutePath,File(info.dataDir,"code_cache").absolutePath,
                libraries(info).absolutePath,parent)
    }
    override fun instantiateClassLoader(cl:ClassLoader,info:ApplicationInfo):ClassLoader {
        if(!ready(info))return super.instantiateClassLoader(cl,info)
        return try {
            imported(cl,info).also { Log.i(TAG,"Private, original GTA activity classloader installed") }
        }catch(failure:RuntimeException) {
            Log.e(TAG,"Cannot load personal GTA APK",failure)
            super.instantiateClassLoader(cl,info)
        }
    }
    @Throws(InstantiationException::class,IllegalAccessException::class,ClassNotFoundException::class)
    override fun instantiateActivity(cl:ClassLoader,name:String,intent:Intent?):Activity {
        if(name!=ORIGINAL)return super.instantiateActivity(cl,name,intent)
        val path=intent?.getStringExtra("com.postlain.runtime.GAME_FOLDER_PATH")
        if(path!=null) {
            val root=try { File(path).canonicalFile }
                     catch (_:IOException) { throw InstantiationException("GTA game root path invalid") }
            if(!RuntimeHostFolderAccess.allowed(Uri.fromFile(root)) ||
                !PostlainNativePath.configure(root.absolutePath))
                throw InstantiationException("GTA native game data is inaccessible")
        }
        var runtime=cl
        try { runtime.loadClass(ORIGINAL) }
        catch(missing:ClassNotFoundException) {
            val info=ApplicationInfo()
            info.dataDir="/data/user/0/"+(intent?.component?.packageName
                ?: throw InstantiationException("Missing game component"))
            if(!ready(info))throw missing
            runtime=imported(cl,info)
        }
        return super.instantiateActivity(runtime,name,intent)
    }
}
