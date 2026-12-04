#ifndef POSTLAIN_ANDROID_INTELLIGENCE_H
#define POSTLAIN_ANDROID_INTELLIGENCE_H
#include "platform/abi/postlain_platform.h"

#ifdef __cplusplus
extern "C" {
#endif

/* Public Android OS APIs only. Probes are explicit, no background work.
 * V1 stand-alone structs are deliberately separate from frozen Platform ABI 1.0.
 * Presence bits describe observations, not authorization for privileged actions.
 */
enum { PLP_ANDROID_INTELLIGENCE_MAJOR=1, PLP_ANDROID_INTELLIGENCE_MINOR=0 };
enum {
    PLP_ANDROID_OBS_BATTERY=1u, PLP_ANDROID_OBS_THERMAL=2u,
    PLP_ANDROID_OBS_MEMORY=4u, PLP_ANDROID_OBS_DISPLAY=8u,
    PLP_ANDROID_OBS_NOTIFICATION_PERMISSION=16u, PLP_ANDROID_OBS_VULKAN=32u,\n    PLP_ANDROID_OBS_OVERLAY_PERMISSION=64u, PLP_ANDROID_OBS_USAGE_PERMISSION=128u
};
enum {
    PLP_ANDROID_CAP_BATTERY=1u, PLP_ANDROID_CAP_THERMAL=2u,
    PLP_ANDROID_CAP_MEMORY=4u, PLP_ANDROID_CAP_DISPLAY=8u,
    PLP_ANDROID_CAP_NOTIFY=16u, PLP_ANDROID_CAP_VULKAN=32u,\n    PLP_ANDROID_CAP_OVERLAY=64u, PLP_ANDROID_CAP_USAGE=128u
};

typedef struct plp_android_native_sample {
    uint32_t struct_size;
    uint32_t valid; /* 1 = OS counters were sampled, not performance pressure */
    uint64_t monotonic_ns;
    uint64_t process_cpu_ns;
    uint64_t process_peak_rss_bytes; /* getrusage peak, not live RSS */
    uint64_t system_available_memory_bytes; /* 0 if not available */
    uint64_t system_total_memory_bytes; /* 0 if not available */
} plp_android_native_sample;

typedef struct plp_android_graphics_info {
    uint32_t struct_size;
    uint32_t available; /* physical device enumerated, Vulkan initialized */
    uint32_t device_count;
    uint32_t api_major;
    uint32_t api_minor;
    uint32_t api_patch;
    uint32_t driver_version_raw; /* vendor-defined, do not decode generically */
    uint32_t vendor_id;
    uint32_t device_id;
    char device_name[256]; /* ASCII/UTF-8 terminated as exposed by driver */
} plp_android_graphics_info;

/* Java/SDK host owns the authorization and freshness of this observation.
 * 0 observation mask is permitted; unknowns remain unknown. Thermal is Android
 * PowerManager thermal status enumeration (NOT degrees C). All numeric fields
 * absent in observed_mask must be zero.
 */
typedef struct plp_android_system_observation {
    uint32_t struct_size;
    uint32_t observed_mask;
    uint64_t generation;
    uint64_t monotonic_ns;
    uint32_t battery_permille; /* 0..1000, if known */
    uint32_t thermal_status; /* Android 0..6, if known */
    uint64_t memory_available_bytes;
    uint64_t memory_total_bytes;
    uint32_t display_width_pixels;
    uint32_t display_height_pixels;
    uint32_t refresh_millihz;
    uint32_t notification_permission; /* 0=denied, 1=granted if known */\n    uint32_t overlay_permission; /* Android Settings.canDrawOverlays */\n    uint32_t usage_permission; /* Android AppOpsManager usage access */
} plp_android_system_observation;

/* Pure validation/translation. No allocations, system reads or background jobs.
 * Bits not observed remain unknown; reports cannot grant OS permissions. */
plf_status plp_android_validate_system_observation(
    const plp_android_system_observation* observation);
plf_status plp_android_capability_snapshot(
    const plp_android_system_observation* observation,
    uint32_t vulkan_available, plc_capability_snapshot* out);

/* Conservative workload feedback from a caller-delimited CPU-time window and
 * Android public observations. CPU = process CPU time / wall time (per one core);
 * memory = occupied-memory fraction; thermal = Android severity mapped to a
 * policy-risk tier; energy = low-battery policy tier. NONE are measured GPU
 * utilization, hardware power or system-wide CPU scheduler pressure.
 * Requires observed memory + thermal + two valid native samples, otherwise
 * returns PLF_NOT_FOUND; output remains untouched on error. */
plf_status plp_android_build_resource_signal(
    const plp_android_system_observation* observation,
    const plp_android_native_sample* before,
    const plp_android_native_sample* after,
    uint64_t generation, uint32_t max_workers, uint32_t max_pending,
    plp_resource_signal* out);

/* On Android, read-on-demand process CPU/peak RSS and basic system memory.
 * Non-Android builds return PLF_NOT_FOUND, leaving out untouched. */
plf_status plp_android_collect_native(plp_android_native_sample* out);

/* On Android API>=24 with libvulkan, enumerates the real physical device and
 * returns driver-advertised Vulkan version. No device/context is retained.
 * This is a feature probe, not GPU load/clock/thermal measurement. */
plf_status plp_android_probe_graphics(plp_android_graphics_info* out);

#ifdef __cplusplus
}
#endif
#endif
