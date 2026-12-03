#include "platforms/android/adapters/postlain_gles2.h"
#include "products/launcher/postlain_launcher.h"
#include <jni.h>
#include <new>
#include <cstdint>

namespace {
struct NativeSession { pll_launcher* launcher=nullptr; pxe_frame* frame=nullptr; uint32_t width=0,height=0; };
NativeSession* as_session(jlong handle) {return reinterpret_cast<NativeSession*>(static_cast<intptr_t>(handle));}
}
extern "C" JNIEXPORT jlong JNICALL Java_com_postlain_launcher_MainActivity_nativeCreate(JNIEnv*,jobject){
    auto* s=new(std::nothrow) NativeSession{};
    if(!s)return 0;
    const auto* api=pll_get_api(PLL_ABI_MAJOR,PLL_ABI_MINOR);
    if(!api||api->create(0,&s->launcher)!=PLF_OK){delete s;return 0;}
    return static_cast<jlong>(reinterpret_cast<intptr_t>(s));
}
extern "C" JNIEXPORT void JNICALL Java_com_postlain_launcher_MainActivity_nativeDestroy(JNIEnv*,jobject,jlong handle){
    auto* s=as_session(handle);if(!s)return;
    // The native session is destroyed on its single owning Controller HandlerThread.
    if(s->frame)pxe_get_api(1,0)->frame_destroy(s->frame);
    if(s->launcher)pll_get_api(1,0)->destroy(s->launcher);
    delete s;
}
extern "C" JNIEXPORT jint JNICALL Java_com_postlain_launcher_MainActivity_nativeSetLibraryCount(JNIEnv*,jobject,jlong handle,jint count){
    auto* s=as_session(handle);
    if(!s||!s->launcher||count<0)return static_cast<jint>(PLF_INVALID_ARGUMENT);
    return static_cast<jint>(pll_get_api(1,0)->set_library_count(s->launcher,static_cast<uint32_t>(count)));
}
// The active Android View console ticks native state on an owned HandlerThread.
// The separate GLES2 reference renderer is dormant; UI animation is not double-rendered.
extern "C" JNIEXPORT jint JNICALL Java_com_postlain_launcher_MainActivity_nativeTick(JNIEnv*,jobject,jlong handle,jfloat delta){
    auto* s=as_session(handle);
    if(!s||!s->launcher)return static_cast<jint>(PLF_INVALID_ARGUMENT);
    return static_cast<jint>(pll_get_api(PLL_ABI_MAJOR,PLL_ABI_MINOR)->tick(s->launcher,delta));
}
extern "C" JNIEXPORT jint JNICALL Java_com_postlain_launcher_MainActivity_nativeGlReset(JNIEnv*,jobject){
    return static_cast<jint>(postlain_gles2_reset());
}
extern "C" JNIEXPORT jint JNICALL Java_com_postlain_launcher_MainActivity_nativeInput(JNIEnv*,jobject,jlong handle,jint action){
    auto* s=as_session(handle);
    return !s ? static_cast<jint>(PLF_INVALID_ARGUMENT) : static_cast<jint>(pll_get_api(1,0)->input(s->launcher,static_cast<pll_action>(action)));
}
extern "C" JNIEXPORT jint JNICALL Java_com_postlain_launcher_MainActivity_nativeRender(JNIEnv*,jobject,jlong handle,jint w,jint h,jfloat delta){
    auto* s=as_session(handle);
    if(!s||w<=0||h<=0)return PLF_INVALID_ARGUMENT;
    const auto* api=pll_get_api(1,0);
    const auto* experience=pxe_get_api(1,0);
    if(!s->frame||s->width!=static_cast<uint32_t>(w)||s->height!=static_cast<uint32_t>(h)){
        if(s->frame)experience->frame_destroy(s->frame);
        s->frame=nullptr;
        const plf_status created=experience->frame_create(static_cast<uint32_t>(w),static_cast<uint32_t>(h),&s->frame);
        if(created!=PLF_OK)return created;
        s->width=static_cast<uint32_t>(w);s->height=static_cast<uint32_t>(h);
    }
    plf_status result=api->tick(s->launcher,delta);
    if(result==PLF_OK)result=api->draw(s->launcher,s->frame,s->width,s->height);
    if(result==PLF_OK)result=postlain_gles2_draw(experience,s->frame,s->width,s->height);
    return static_cast<jint>(result);
}

extern "C" JNIEXPORT jintArray JNICALL Java_com_postlain_launcher_MainActivity_nativeSnapshot(JNIEnv* env,jobject,jlong handle){
    auto* session=as_session(handle);
    if(!session||!session->launcher)return nullptr;
    const auto* api=pll_get_api(PLL_ABI_MAJOR,PLL_ABI_MINOR);
    if(!api||!api->snapshot)return nullptr;
    pll_snapshot state{};state.struct_size=sizeof(pll_snapshot);
    if(api->snapshot(session->launcher,&state)!=PLF_OK)return nullptr;
    const jint values[]={
        static_cast<jint>(state.screen),static_cast<jint>(state.selected_tab),
        static_cast<jint>(state.selected_item),static_cast<jint>(state.visible_start),
        static_cast<jint>(state.library_count),static_cast<jint>(state.system_reduce_motion),
        static_cast<jint>(state.opened_item),static_cast<jint>(state.boot_progress*1000.0F)
    };
    jintArray out=env->NewIntArray(8);
    if(out)env->SetIntArrayRegion(out,0,8,values);
    return out;
}
