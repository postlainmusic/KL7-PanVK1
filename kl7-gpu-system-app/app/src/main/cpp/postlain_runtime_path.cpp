#include <jni.h>
#include <unistd.h>
#include <cerrno>
#include <android/log.h>
#include <cstdlib>
#include <cstring>

extern "C" JNIEXPORT jboolean JNICALL
Java_com_postlain_kl7gpusystem_PostlainNativePath_nativeConfigureGameRoot(
        JNIEnv *env,jclass,jstring folder) {
    if (!folder) return JNI_FALSE;
    const char *path=env->GetStringUTFChars(folder,nullptr);
    if(!path)return JNI_FALSE;
    // The Java caller already validates canonical containment in POSTLAIN/Games.
    // Never modify another application's process or system property.
    const int rc=chdir(path);
    if(rc==0)setenv("POSTLAIN_GTA_GAME_DATA",path,1);
    else __android_log_print(ANDROID_LOG_ERROR,"POSTLAIN_RUNTIME",
        "Game data working directory rejected, errno=%d",errno);
    env->ReleaseStringUTFChars(folder,path);
    return rc==0?JNI_TRUE:JNI_FALSE;
}
