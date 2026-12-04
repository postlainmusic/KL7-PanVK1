#ifndef POSTLAIN_TECHNOLOGY_BRIDGE_H
#define POSTLAIN_TECHNOLOGY_BRIDGE_H
/* Adaptive Technology Bridge 1.0. Genuine Android NDK Vulkan WSI, AAudio,
 * AInputEvent consumer; no CPU fake display or simulated audio.
 * App owns ple_engine and native Android window; bridge retains a window
 * reference while attached, not the owning app's original reference.
 * All public functions are owner-thread-only and externally serialized with
 * destroy; AAudio data callback is OS-managed and never calls owner APIs.
 */
#include "experience/abi/postlain_experience.h"
#ifdef __cplusplus
extern "C" {
#endif
enum { PLT_ABI_MAJOR=1, PLT_ABI_MINOR=3 };
typedef struct plt_bridge plt_bridge;
typedef uint32_t plt_present_policy;
enum { PLT_PRESENT_BALANCED=0, PLT_PRESENT_LOW_LATENCY=1, PLT_PRESENT_POWER_SAVING=2 };
typedef uint32_t plt_gpu_backend;
enum { PLT_GPU_NONE=0, PLT_GPU_VULKAN=1 };
typedef struct plt_config {
  uint32_t struct_size, present_policy;
  ple_engine* experience;  /* borrowed; must outlive bridge */
  uint64_t reserved[2];
} plt_config;
typedef struct plt_color_frame {
  uint32_t struct_size, reserved;
  uint64_t now_ns;          /* monotonic host time */
  float rgba[4];            /* finite clamped color components [0,1] */
} plt_color_frame;
/* ABI 1.1: RGBA8 host pixels, row stride in bytes; pointer is borrowed only
 * during the synchronous call. GPU copy uses persistent coherent staging.
 * Width/height may differ from swapchain: nearest-neighbor upload scaling.
 * No successful present is reported by a host without Android Vulkan WSI. */
typedef struct plt_image_frame {
  uint32_t struct_size, reserved;
  uint64_t now_ns;
  const uint8_t* pixels_rgba8;
  uint32_t width, height, stride_bytes;
} plt_image_frame;
/* ABI 1.2: instanced Vulkan 1.0 scene. Five vec4 per instance are std430
 * layout compatible. Each pointer is borrowed synchronously; the driver
 * consumes an owned staging copy, never an app-owned allocation asynchronously.
 * Supported subset: flat/gradient rounded rectangles, alpha and clipping.
 * Textures/text/shadows require explicit CPU fallback; never fake parity. */
typedef struct plt_scene_instance {
  float rect[4], clip[4], color_start[4], color_end[4], effects[4];
} plt_scene_instance;
typedef struct plt_scene_frame {
  uint32_t struct_size, reserved;
  uint64_t now_ns;
  uint32_t width, height, instance_count, background_rgba;
  const plt_scene_instance* instances; /* count <= 512 */
} plt_scene_frame;
/* ABI 1.3: actual driver timestamps, not CPU fence duration.
 * Count==0 and supported==0 explicitly mean NOT MEASURED. */
typedef struct plt_gpu_timing {
  uint32_t struct_size, supported, valid_bits, reserved;
  uint64_t last_ns, p95_ns, samples;
} plt_gpu_timing;
typedef struct plt_audio_config {
  uint32_t struct_size, sample_rate, channels, ring_frames;
  uint32_t reserved;
} plt_audio_config;
typedef struct plt_snapshot {
  uint32_t struct_size, gpu_backend, present_policy, surface_attached;
  uint64_t surface_generation, frames_presented, frames_failed, swapchain_rebuilds;
  uint32_t width, height, image_count, audio_running;
  uint32_t audio_sample_rate, audio_channels;
  uint64_t audio_frames_queued, audio_frames_played, audio_underruns, input_events;
} plt_snapshot;
/* Android window is an ANativeWindow*. Caller must retain a live reference
 * during the call; the bridge acquires its own until detach/destroy.
 * For JNI callers use ANativeWindow_fromSurface and release caller reference.
 * On non-Android builds, hardware functions return PLF_NOT_FOUND.
 */
typedef struct plt_api_v1 {
  uint32_t struct_size, major, minor;
  plf_status (*create)(const plt_config*,plt_bridge**);
  plf_status (*destroy_checked)(plt_bridge**);
  plf_status (*attach_window)(plt_bridge*,void* android_native_window,uint64_t generation);
  plf_status (*detach_window)(plt_bridge*);
  plf_status (*present_clear)(plt_bridge*,const plt_color_frame*);
  plf_status (*audio_start)(plt_bridge*,const plt_audio_config*);
  plf_status (*audio_write)(plt_bridge*,const int16_t* interleaved,uint32_t frames);
  plf_status (*audio_stop)(plt_bridge*);
  /* AInputEvent* from NativeActivity/InputQueue, consumed synchronously;
   * caller retains ownership and remains responsible for finishEvent.
   * Pass only on the EE owner thread; event is marshaled via EE event router.
   */
  plf_status (*input_dispatch)(plt_bridge*,const void* android_input_event);
  plf_status (*snapshot)(plt_bridge*,plt_snapshot*);
  /* 1.1 suffix preserves the original table prefix. SPIR-V words must be
   * validated by the GPU driver; cache owns the compiled VkShaderModule,
   * persists across surface-independent frames, and is bounded to 32 IDs. */
  plf_status (*present_image)(plt_bridge*,const plt_image_frame*);
  plf_status (*shader_store)(plt_bridge*,uint64_t id,const uint32_t* spirv,uint32_t word_count);
  plf_status (*shader_remove)(plt_bridge*,uint64_t id);
  /* ABI 1.2 append-only: output=0 if device WSI lacks COLOR_ATTACHMENT,
   * shader pipeline creation failed or host is not Android. */
  plf_status (*scene_supported)(plt_bridge*,uint32_t* supported);
  plf_status (*present_scene)(plt_bridge*,const plt_scene_frame*);
  plf_status (*gpu_timing)(plt_bridge*,plt_gpu_timing*);
} plt_api_v1;
const plt_api_v1* plt_get_api(uint32_t major,uint32_t minimum_minor);
#ifdef __cplusplus
}
#endif
#endif
