package com.postlain.kl7gpusystem;

/** Early-process data-root bridge, called by the Activity factory before onCreate. */
final class PostlainNativePath {
    private PostlainNativePath(){}
    static { System.loadLibrary("postlain_runtime_path"); }
    private static native boolean nativeConfigureGameRoot(String path);
    static boolean configure(String path) {
        try{return nativeConfigureGameRoot(path);}
        catch(UnsatisfiedLinkError|SecurityException failure) {
            android.util.Log.e("POSTLAIN_RUNTIME","Data path JNI unavailable",failure);
            return false;
        }
    }
}
