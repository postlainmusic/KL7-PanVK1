#pragma once
#include "experience/bridge/abi/postlain_technology_bridge.h"
#include <cstdint>
struct plt_android_gpu;
struct plt_android_audio;
/* Each function has real Android NDK hardware implementation in its .cpp.
 * All state changes except AAudio callback occur on owner thread. */
plf_status plt_android_gpu_create(void* window,plt_present_policy policy,plt_android_gpu** out);
plf_status plt_android_gpu_present(plt_android_gpu*,const float rgba[4]);
plf_status plt_android_gpu_present_pixels(plt_android_gpu*,const uint8_t*,uint32_t width,uint32_t height,uint32_t stride);
plf_status plt_android_gpu_shader_store(plt_android_gpu*,uint64_t,const uint32_t*,uint32_t);
plf_status plt_android_gpu_shader_remove(plt_android_gpu*,uint64_t);
plf_status plt_android_gpu_scene_supported(plt_android_gpu*,uint32_t*);
plf_status plt_android_gpu_present_scene(plt_android_gpu*,const plt_scene_frame*);
plf_status plt_android_gpu_timing(plt_android_gpu*,plt_gpu_timing*);
void plt_android_gpu_destroy(plt_android_gpu*);
uint64_t plt_android_gpu_rebuild_count(plt_android_gpu*);
void plt_android_gpu_dimensions(plt_android_gpu*,uint32_t* w,uint32_t* h,uint32_t* count);
plf_status plt_android_audio_start(const plt_audio_config*,plt_android_audio**);
plf_status plt_android_audio_write(plt_android_audio*,const int16_t*,uint32_t);
void plt_android_audio_stop(plt_android_audio*,plt_snapshot* final);
void plt_android_audio_observe(plt_android_audio*,plt_snapshot*);
plf_status plt_android_translate_input(const void* android_event,uint64_t surface_generation,ple_event* out);
