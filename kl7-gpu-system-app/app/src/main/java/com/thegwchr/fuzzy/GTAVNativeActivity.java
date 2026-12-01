package com.thegwchr.fuzzy;

import android.app.NativeActivity;
import android.os.Bundle;
import android.util.Log;
import android.view.WindowManager;
import java.io.File;
import dalvik.system.DexClassLoader;

/**
 * POSTLAIN's independently written Android NativeActivity compatibility
 * wrapper for a user-imported personal ARM64 game runtime. The original
 * executable and resources are never committed to the POSTLAIN repository.
 *
 * The original runtime exposes ANativeActivity_onCreate. Successful loader
 * initialization does not by itself establish playable GTA V on Mali.
 */
public final class GTAVNativeActivity extends NativeActivity {
    private static final String TAG="POSTLAIN_GTAV_NATIVE";
    private ClassLoader runtimeLoader;

    @Override public ClassLoader getClassLoader() {
        if(runtimeLoader!=null)return runtimeLoader;
        try {
            File importDir=new File(getNoBackupFilesDir(),"runtime-import");
            File source=new File(importDir,"gtav-personal.apk");
            File libraries=new File(importDir,"native");
            File mainLibrary=new File(libraries,"libgtav.so");
            File bridge=new File(libraries,"libfzvulkan.so");
            if(source.isFile()&&source.canRead()&&
               mainLibrary.isFile()&&mainLibrary.canRead()&&
               bridge.isFile()&&bridge.canRead()&&
               !source.canWrite()&&!mainLibrary.canWrite()&&!bridge.canWrite()) {
                // AOSP NativeActivity resolves android.app.lib_name using
                // BaseDexClassLoader.findLibrary and passes this loader to JNI.
                runtimeLoader=new DexClassLoader(source.getAbsolutePath(),
                    getCodeCacheDir().getAbsolutePath(),
                    libraries.getAbsolutePath(),super.getClassLoader());
                return runtimeLoader;
            }
        }catch(RuntimeException failure) {
            Log.e(TAG,"Personal native engine classloader unavailable",failure);
        }
        return super.getClassLoader();
    }

    @Override protected void onCreate(Bundle state) {
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN,
            WindowManager.LayoutParams.FLAG_FULLSCREEN);
        try {
            // Real NativeActivity startup: own Surface, input queue, callbacks
            // and ANativeActivity_onCreate from the original libgtav.so.
            super.onCreate(state);
            Log.i(TAG,"NativeActivity initialization returned; gameplay unverified");
        }catch(RuntimeException|UnsatisfiedLinkError failure) {
            Log.e(TAG,"Original native engine failed to initialize",failure);
            finish();
        }
    }
}
