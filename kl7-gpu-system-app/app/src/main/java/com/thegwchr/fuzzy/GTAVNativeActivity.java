package com.thegwchr.fuzzy;

import android.app.NativeActivity;
import android.content.res.loader.ResourcesLoader;
import android.content.res.loader.ResourcesProvider;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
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
    static { System.loadLibrary("postlain_runtime_path"); }
    private static native boolean nativeConfigureGameRoot(String path);
    private ClassLoader runtimeLoader;
    private ResourcesLoader assetsLoader;
    private ResourcesProvider assetsProvider;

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

    private void installPersonalAssets() {
        File apk=new File(new File(getNoBackupFilesDir(),"runtime-import"),"gtav-personal.apk");
        if(!apk.isFile()||apk.canWrite())return;
        try(ParcelFileDescriptor descriptor=ParcelFileDescriptor.open(
                apk,ParcelFileDescriptor.MODE_READ_ONLY)){
            assetsProvider=ResourcesProvider.loadFromApk(descriptor);
            assetsLoader=new ResourcesLoader();
            assetsLoader.addProvider(assetsProvider);
            getResources().addLoaders(assetsLoader);
            Log.i(TAG,"Original personal APK assets mapped for NativeActivity");
        }catch(Exception failure){
            Log.w(TAG,"Optional native assets mapping unavailable",failure);
        }
    }

    @Override protected void onCreate(Bundle state) {
        installPersonalAssets();
        String gameRoot=getIntent().getStringExtra("com.postlain.runtime.GAME_FOLDER_PATH");
        if(gameRoot!=null&&!gameRoot.isEmpty()&&!nativeConfigureGameRoot(gameRoot)){
            Log.e(TAG,"Game data directory cannot be mapped into native runtime");
            finish();
            return;
        }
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
    @Override protected void onDestroy(){
        try{super.onDestroy();}
        finally{
            if(assetsLoader!=null){
                try{getResources().removeLoaders(assetsLoader);}
                catch(RuntimeException ignored){}
            }
            if(assetsProvider!=null){
                try{assetsProvider.close();}
                catch(RuntimeException ignored){}
            }
        }
    }
}
