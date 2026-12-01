package com.postlain.kl7gpusystem;

import android.app.AppComponentFactory;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.util.Log;
import dalvik.system.DexClassLoader;
import java.io.File;

/**
 * Loads the user's original, locally imported GTA NativeActivity Java class
 * without replacing its callbacks. All app components remain parent-first.
 * No third-party binaries or classes are committed to POSTLAIN source.
 */
public final class PostlainComponentFactory extends AppComponentFactory {
    private static final String TAG="POSTLAIN_GAME_RUNTIME";
    private static final String ORIGINAL="com.thegwchr.fuzzy.GTAVNativeActivity";
    private static File source(ApplicationInfo info) {
        return new File(info.dataDir,"no_backup/runtime-import/gtav-personal.apk");
    }
    private static File libraries(ApplicationInfo info) {
        return new File(info.dataDir,"no_backup/runtime-import/native");
    }
    private static boolean ready(ApplicationInfo info) {
        File apk=source(info),libs=libraries(info);
        return apk.isFile()&&apk.canRead()&&!apk.canWrite()&&
            new File(libs,"libngtr.so").isFile()&&
            new File(libs,"libgtav.so").isFile()&&
            new File(libs,"libfzvulkan.so").isFile();
    }
    private static ClassLoader imported(ClassLoader parent,ApplicationInfo info) {
        return new DexClassLoader(source(info).getAbsolutePath(),
            new File(info.dataDir,"code_cache").getAbsolutePath(),
            libraries(info).getAbsolutePath(),parent);
    }

    @Override public ClassLoader instantiateClassLoader(ClassLoader cl,ApplicationInfo info) {
        if(!ready(info))return super.instantiateClassLoader(cl,info);
        try {
            ClassLoader original=imported(cl,info);
            Log.i(TAG,"Private, original GTA activity classloader installed");
            return original;
        }catch(RuntimeException failure) {
            Log.e(TAG,"Cannot load personal GTA APK",failure);
            return super.instantiateClassLoader(cl,info);
        }
    }

    @Override public Activity instantiateActivity(ClassLoader cl,String name,Intent intent)
            throws InstantiationException,IllegalAccessException,ClassNotFoundException {
        if(!ORIGINAL.equals(name))return super.instantiateActivity(cl,name,intent);
        if(intent!=null){
            String path=intent.getStringExtra("com.postlain.runtime.GAME_FOLDER_PATH");
            if(path!=null){
                try {
                    File root=new File(path).getCanonicalFile();
                    if(!RuntimeHostFolderAccess.allowed(android.net.Uri.fromFile(root))||
                       !PostlainNativePath.configure(root.getAbsolutePath()))
                        throw new InstantiationException("GTA native game data is inaccessible");
                }catch(java.io.IOException failure) {
                    throw new InstantiationException("GTA game root path invalid");
                }
            }
        }
        // Existing app loader may have been created before personal APK import.
        ClassLoader runtime=cl;
        try {
            runtime.loadClass(ORIGINAL);
        }catch(ClassNotFoundException missing) {
            ApplicationInfo info=new ApplicationInfo();
            info.dataDir="/data/user/0/"+intent.getComponent().getPackageName();
            if(!ready(info))throw missing;
            runtime=imported(cl,info);
        }
        return super.instantiateActivity(runtime,name,intent);
    }
}
