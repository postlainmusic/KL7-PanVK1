package com.postlain.kl7gpusystem
import android.util.Log

/** Process-start JNI adapter: native symbol and class name must remain stable. */
internal object PostlainNativePath {
    init { System.loadLibrary("postlain_runtime_path") }
    @JvmStatic private external fun nativeConfigureGameRoot(path:String):Boolean
    @JvmStatic fun configure(path:String):Boolean =
        try { nativeConfigureGameRoot(path) }
        catch(failure:UnsatisfiedLinkError) {
            Log.e("POSTLAIN_RUNTIME","Data path JNI unavailable",failure)
            false
        } catch(failure:SecurityException) {
            Log.e("POSTLAIN_RUNTIME","Data path JNI unavailable",failure)
            false
        }
}
