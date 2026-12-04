#include "experience/bridge/abi/postlain_technology_bridge.h"
#include <algorithm>
#include <atomic>
#include <cmath>
#include <cstdint>
#include <new>
#include <thread>
#if defined(__ANDROID__)
#include "experience/bridge/src/android_internal.hpp"
#include <android/native_window.h>
#include <time.h>
#endif
struct plt_bridge {
  std::atomic_flag gate=ATOMIC_FLAG_INIT;
  const std::thread::id owner=std::this_thread::get_id();
  ple_engine* experience=nullptr;
  const ple_api_v1* ee=nullptr;
  uint32_t policy=0;
  uint64_t generation=0, presented=0, failed=0, recreates=0, inputs=0;
  uint64_t finished_audio_queued=0,finished_audio_played=0,finished_audio_underruns=0;
#if defined(__ANDROID__)
  ANativeWindow* window=nullptr;
  plt_android_gpu* gpu=nullptr;
  plt_android_audio* audio=nullptr;
#endif
};
namespace {
struct Guard { plt_bridge* b; ~Guard(){b->gate.clear(std::memory_order_release);} };
template<class F> plf_status call(plt_bridge* b,F&& f) noexcept {
  if(!b) return PLF_INVALID_ARGUMENT;
  if(b->gate.test_and_set(std::memory_order_acquire)) return PLF_INVALID_STATE;
  Guard unlock{b};
  if(b->owner!=std::this_thread::get_id()) return PLF_INVALID_STATE;
  try{return f();}catch(const std::bad_alloc&){return PLF_OUT_OF_MEMORY;}catch(...){return PLF_INTERNAL_ERROR;}
}
plf_status create(const plt_config* config,plt_bridge** out) noexcept {
  if(!out) return PLF_INVALID_ARGUMENT;
  *out=nullptr;
  if(!config || config->struct_size!=sizeof(*config) || !config->experience ||
     config->present_policy>PLT_PRESENT_POWER_SAVING ||
     config->reserved[0] || config->reserved[1]) return PLF_INVALID_ARGUMENT;
  auto* ee=ple_get_api(PLE_ABI_MAJOR,PLE_ABI_MINOR);
  if(!ee || ee->struct_size<sizeof(ple_api_v1)) return PLF_INCOMPATIBLE_SERVICE;
  ple_snapshot snapshot{}; snapshot.struct_size=sizeof(snapshot);
  const auto status=ee->snapshot(config->experience,&snapshot);
  if(status!=PLF_OK) return status;
  auto* b=new(std::nothrow) plt_bridge;
  if(!b) return PLF_OUT_OF_MEMORY;
  b->experience=config->experience; b->ee=ee; b->policy=config->present_policy;
  *out=b;return PLF_OK;
}
plf_status destroy_checked(plt_bridge** pointer) noexcept {
  if(!pointer || !*pointer) return PLF_INVALID_ARGUMENT;
  auto* b=*pointer;
  if(b->gate.test_and_set(std::memory_order_acquire)) return PLF_INVALID_STATE;
  if(b->owner!=std::this_thread::get_id()){
    b->gate.clear(std::memory_order_release);return PLF_INVALID_STATE;
  }
#if defined(__ANDROID__)
  if(b->gpu || b->window) {
    b->gate.clear(std::memory_order_release);
    return PLF_INVALID_STATE; /* explicit detach avoids stale EE surface */
  }
  if(b->audio){plt_android_audio_stop(b->audio,nullptr);b->audio=nullptr;}
#endif
  /* External experience handle stays owned by application. */
  delete b;*pointer=nullptr;return PLF_OK;
}
plf_status attach_window(plt_bridge* b,void* native,uint64_t generation) noexcept {
  return call(b,[&]()->plf_status {
    if(!native || !generation || generation<=b->generation) return PLF_INVALID_ARGUMENT;
#if defined(__ANDROID__)
    if(b->gpu) return PLF_INVALID_STATE; /* Explicit detach before reattach. */
    auto* window=static_cast<ANativeWindow*>(native);
    ANativeWindow_acquire(window);
    plt_android_gpu* candidate=nullptr;
    const auto status=plt_android_gpu_create(window,b->policy,&candidate);
    if(status!=PLF_OK){ANativeWindow_release(window);return status;}
    uint32_t w=0,h=0,images=0;
    plt_android_gpu_dimensions(candidate,&w,&h,&images);
    ple_surface surface{};
    surface.struct_size=sizeof(surface);surface.width=w;surface.height=h;
    surface.generation=generation;surface.native_surface=window;
    const auto accepted=b->ee->attach_surface(b->experience,&surface);
    if(accepted!=PLF_OK){plt_android_gpu_destroy(candidate);ANativeWindow_release(window);return accepted;}
    b->gpu=candidate;b->window=window;b->generation=generation;
    return PLF_OK;
#else
    (void)generation;
    return PLF_NOT_FOUND;
#endif
  });
}
plf_status detach_window(plt_bridge* b) noexcept {
  return call(b,[&]()->plf_status {
#if defined(__ANDROID__)
    if(!b->gpu) return PLF_NOT_FOUND;
    /* Do not destroy hardware before EE has invalidated frame and input leases. */
    const auto status=b->ee->detach_surface(b->experience);
    if(status!=PLF_OK) return status;
    plt_android_gpu_destroy(b->gpu);b->gpu=nullptr;
    ANativeWindow_release(b->window);b->window=nullptr;
    return PLF_OK;
#else
    return PLF_NOT_FOUND;
#endif
  });
}
plf_status present_clear(plt_bridge* b,const plt_color_frame* frame) noexcept {
  return call(b,[&]()->plf_status {
    if(!frame || frame->struct_size!=sizeof(*frame) || frame->reserved)
      return PLF_INVALID_ARGUMENT;
    for(float v:frame->rgba) if(!std::isfinite(v) || v<0.f || v>1.f)
      return PLF_INVALID_ARGUMENT;
#if defined(__ANDROID__)
    if(!b->gpu) return PLF_INVALID_STATE;
    ple_frame_token token{};token.struct_size=sizeof(token);
    const auto begin=b->ee->begin_frame(b->experience,frame->now_ns,&token);
    if(begin!=PLF_OK)return begin;
    const auto result=plt_android_gpu_present(b->gpu,frame->rgba);
    if(result!=PLF_OK){b->ee->cancel_frame(b->experience,&token);++b->failed;return result;}
    struct timespec timestamp{};
    const uint64_t completed_ns=clock_gettime(CLOCK_MONOTONIC,&timestamp)==0?
      static_cast<uint64_t>(timestamp.tv_sec)*1000000000ULL+
      static_cast<uint64_t>(timestamp.tv_nsec):frame->now_ns;
    const auto end=b->ee->end_frame(b->experience,&token,
                                  completed_ns>=frame->now_ns?completed_ns:frame->now_ns);
    if(end!=PLF_OK){++b->failed;return end;}
    ++b->presented;return PLF_OK;
#else
    (void)frame;return PLF_NOT_FOUND;
#endif
  });
}
plf_status audio_start(plt_bridge* b,const plt_audio_config* config) noexcept {
  return call(b,[&]()->plf_status {
    if(!config || config->struct_size!=sizeof(*config) || config->reserved ||
       config->channels==0 || config->channels>2 || config->ring_frames<256 ||
       config->ring_frames>65536 || config->sample_rate<8000 || config->sample_rate>192000)
      return PLF_INVALID_ARGUMENT;
#if defined(__ANDROID__)
    if(b->audio)return PLF_ALREADY_EXISTS;
    return plt_android_audio_start(config,&b->audio);
#else
    return PLF_NOT_FOUND;
#endif
  });
}
plf_status audio_write(plt_bridge* b,const int16_t* pcm,uint32_t frames) noexcept {
  return call(b,[&]()->plf_status {
    if(!pcm || !frames)return PLF_INVALID_ARGUMENT;
#if defined(__ANDROID__)
    if(!b->audio)return PLF_INVALID_STATE;
    return plt_android_audio_write(b->audio,pcm,frames);
#else
    return PLF_NOT_FOUND;
#endif
  });
}
plf_status audio_stop(plt_bridge* b) noexcept {
  return call(b,[&]()->plf_status {
#if defined(__ANDROID__)
    if(!b->audio)return PLF_NOT_FOUND;
    /* Close AAudio before sampling final counters. Sampling first races
     * its last callback and can falsely report zero underruns. */
    plt_snapshot last{};last.struct_size=sizeof(last);
    plt_android_audio_stop(b->audio,&last);
    b->audio=nullptr;
    b->finished_audio_queued+=last.audio_frames_queued;
    b->finished_audio_played+=last.audio_frames_played;
    b->finished_audio_underruns+=last.audio_underruns;
    return PLF_OK;
#else
    return PLF_NOT_FOUND;
#endif
  });
}
plf_status input_dispatch(plt_bridge* b,const void* native) noexcept {
  return call(b,[&]()->plf_status {
    if(!native)return PLF_INVALID_ARGUMENT;
#if defined(__ANDROID__)
    ple_snapshot shot{};shot.struct_size=sizeof(shot);
    const auto state=b->ee->snapshot(b->experience,&shot);
    if(state!=PLF_OK)return state;
    if(!shot.has_surface)return PLF_INVALID_STATE;
    ple_event event{};event.struct_size=sizeof(event);
    const auto decoded=plt_android_translate_input(native,shot.surface_generation,&event);
    if(decoded!=PLF_OK)return decoded;
    const auto routed=b->ee->push_event(b->experience,&event);
    if(routed==PLF_OK)++b->inputs;
    return routed;
#else
    return PLF_NOT_FOUND;
#endif
  });
}
plf_status snapshot(plt_bridge* b,plt_snapshot* out) noexcept {
  return call(b,[&]()->plf_status {
    if(!out || out->struct_size!=sizeof(*out))return PLF_INVALID_ARGUMENT;
    plt_snapshot result{};result.struct_size=sizeof(result);
    result.present_policy=b->policy;result.surface_generation=b->generation;
    result.frames_presented=b->presented;result.frames_failed=b->failed;
    result.swapchain_rebuilds=b->recreates;result.input_events=b->inputs;
    result.audio_frames_queued=b->finished_audio_queued;
    result.audio_frames_played=b->finished_audio_played;
    result.audio_underruns=b->finished_audio_underruns;
#if defined(__ANDROID__)
    if(b->gpu){
      result.surface_attached=1;result.gpu_backend=PLT_GPU_VULKAN;
      plt_android_gpu_dimensions(b->gpu,&result.width,&result.height,&result.image_count);
      result.swapchain_rebuilds=plt_android_gpu_rebuild_count(b->gpu);
    }
    if(b->audio){
      plt_snapshot active{};active.struct_size=sizeof(active);
      plt_android_audio_observe(b->audio,&active);
      result.audio_running=active.audio_running;
      result.audio_sample_rate=active.audio_sample_rate;
      result.audio_channels=active.audio_channels;
      result.audio_frames_queued+=active.audio_frames_queued;
      result.audio_frames_played+=active.audio_frames_played;
      result.audio_underruns+=active.audio_underruns;
    }
#endif
    *out=result;return PLF_OK;
  });
}
plf_status present_image(plt_bridge* b,const plt_image_frame* frame) noexcept {
  return call(b,[&]()->plf_status {
    if(!frame || frame->struct_size!=sizeof(*frame) || frame->reserved ||
       !frame->pixels_rgba8 || !frame->width || !frame->height ||
       frame->width>8192 || frame->height>8192 ||
       static_cast<uint64_t>(frame->width)*4u>frame->stride_bytes)
      return PLF_INVALID_ARGUMENT;
#if defined(__ANDROID__)
    if(!b->gpu)return PLF_INVALID_STATE;
    ple_frame_token token{};token.struct_size=sizeof(token);
    auto status=b->ee->begin_frame(b->experience,frame->now_ns,&token);
    if(status!=PLF_OK)return status;
    status=plt_android_gpu_present_pixels(b->gpu,frame->pixels_rgba8,
                       frame->width,frame->height,frame->stride_bytes);
    if(status!=PLF_OK){
      (void)b->ee->cancel_frame(b->experience,&token);
      ++b->failed;return status;
    }
    struct timespec ts{};
    uint64_t end_ns=frame->now_ns;
    if(clock_gettime(CLOCK_MONOTONIC,&ts)==0 && ts.tv_sec>=0){
      const uint64_t measured=static_cast<uint64_t>(ts.tv_sec)*1000000000ull+
                              static_cast<uint64_t>(ts.tv_nsec);
      if(measured>end_ns)end_ns=measured;
    }
    status=b->ee->end_frame(b->experience,&token,end_ns);
    if(status!=PLF_OK){++b->failed;return status;}
    ++b->presented;return PLF_OK;
#else
    return PLF_NOT_FOUND;
#endif
  });
}
plf_status shader_store(plt_bridge* b,uint64_t id,const uint32_t* words,uint32_t count) noexcept {
  return call(b,[&]()->plf_status {
    if(!id || !words || count<5 || count>262144 || words[0]!=0x07230203u)
      return PLF_INVALID_ARGUMENT;
#if defined(__ANDROID__)
    if(!b->gpu)return PLF_INVALID_STATE;
    return plt_android_gpu_shader_store(b->gpu,id,words,count);
#else
    return PLF_NOT_FOUND;
#endif
  });
}
plf_status shader_remove(plt_bridge* b,uint64_t id) noexcept {
  return call(b,[&]()->plf_status {
    if(!id)return PLF_INVALID_ARGUMENT;
#if defined(__ANDROID__)
    if(!b->gpu)return PLF_INVALID_STATE;
    return plt_android_gpu_shader_remove(b->gpu,id);
#else
    return PLF_NOT_FOUND;
#endif
  });
}
plf_status scene_supported(plt_bridge* b,uint32_t* out) noexcept {
  return call(b,[&]()->plf_status {
    if(!out)return PLF_INVALID_ARGUMENT;
    *out=0;
#if defined(__ANDROID__)
    if(!b->gpu)return PLF_OK;
    return plt_android_gpu_scene_supported(b->gpu,out);
#else
    return PLF_OK;
#endif
  });
}
plf_status present_scene(plt_bridge* b,const plt_scene_frame* frame) noexcept {
  return call(b,[&]()->plf_status {
    if(!frame || frame->struct_size!=sizeof(*frame) || frame->reserved ||
       !frame->width || !frame->height || frame->width>8192 ||
       frame->height>8192 || frame->instance_count>512 ||
       (frame->instance_count && !frame->instances))
      return PLF_INVALID_ARGUMENT;
#if defined(__ANDROID__)
    if(!b->gpu)return PLF_INVALID_STATE;
    uint32_t supported=0;
    const auto available=plt_android_gpu_scene_supported(b->gpu,&supported);
    if(available!=PLF_OK || !supported)return PLF_NOT_FOUND;
    ple_frame_token token{};token.struct_size=sizeof(token);
    auto rc=b->ee->begin_frame(b->experience,frame->now_ns,&token);
    if(rc!=PLF_OK)return rc;
    rc=plt_android_gpu_present_scene(b->gpu,frame);
    if(rc!=PLF_OK){
      (void)b->ee->cancel_frame(b->experience,&token);
      ++b->failed;return rc;
    }
    struct timespec ts{};
    uint64_t end=frame->now_ns;
    if(clock_gettime(CLOCK_MONOTONIC,&ts)==0 && ts.tv_sec>=0){
      const uint64_t tick=static_cast<uint64_t>(ts.tv_sec)*1000000000ull+
                          static_cast<uint64_t>(ts.tv_nsec);
      end=std::max(end,tick);
    }
    rc=b->ee->end_frame(b->experience,&token,end);
    if(rc!=PLF_OK){++b->failed;return rc;}
    ++b->presented;return PLF_OK;
#else
    return PLF_NOT_FOUND;
#endif
  });
}
plf_status gpu_timing(plt_bridge* b,plt_gpu_timing* out) noexcept {
  return call(b,[&]()->plf_status {
    if(!out || out->struct_size!=sizeof(*out))return PLF_INVALID_ARGUMENT;
    plt_gpu_timing result{};result.struct_size=sizeof(result);
#if defined(__ANDROID__)
    if(b->gpu)return plt_android_gpu_timing(b->gpu,out);
#endif
    *out=result;return PLF_OK;
  });
}
const plt_api_v1 api{sizeof(plt_api_v1),PLT_ABI_MAJOR,PLT_ABI_MINOR,
  create,destroy_checked,attach_window,detach_window,present_clear,
  audio_start,audio_write,audio_stop,input_dispatch,snapshot,
  present_image,shader_store,shader_remove,scene_supported,present_scene,gpu_timing};
}
extern "C" const plt_api_v1* plt_get_api(uint32_t major,uint32_t minor) {
  return major==PLT_ABI_MAJOR && minor<=PLT_ABI_MINOR?&api:nullptr;
}
