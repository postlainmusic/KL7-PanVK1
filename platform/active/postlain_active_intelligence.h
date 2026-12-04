#ifndef POSTLAIN_PLATFORM_ACTIVE_INTELLIGENCE_H
#define POSTLAIN_PLATFORM_ACTIVE_INTELLIGENCE_H

#include "platform/abi/postlain_platform.h"

/* Versioned, one-shot workload observation interface. Independent from the
 * frozen Platform Host 1.0 ABI. No implicit scheduler or background sampling.
 * Only explicit workload-specific deltas can be attributed to that workload.
 */
#ifdef __cplusplus
extern "C" {
#endif
enum { PLP_ACTIVE_MAJOR = 1, PLP_ACTIVE_MINOR = 6 };
enum { PLP_ACTIVE_CPU = 1u, PLP_ACTIVE_MEMORY = 2u, PLP_ACTIVE_IO = 4u,
       PLP_ACTIVE_LATENCY = 8u, PLP_ACTIVE_GPU = 16u };
enum { PLP_ACTIVE_SOURCE_NONE = 0, PLP_ACTIVE_SOURCE_PROCESS = 1,
       PLP_ACTIVE_SOURCE_CALLER = 2 };
typedef struct plp_active_sample {
    uint32_t struct_size;
    uint32_t valid_mask;
    uint32_t cpu_logical_count;
    uint32_t reserved;
    uint64_t monotonic_ns;
    uint64_t process_cpu_ns;
    uint64_t process_rss_bytes; /* current RSS if observed, not peak */
    uint64_t process_read_bytes; /* measured process I/O counters when accessible */
    uint64_t process_write_bytes;
    uint64_t operation_count; /* caller-reported completed operations */
} plp_active_sample;

typedef struct plp_active_observation {
    uint32_t struct_size;
    uint32_t observed_mask;
    uint32_t cpu_source;
    uint32_t io_source;
    uint64_t interval_ns;
    uint64_t process_cpu_delta_ns;
    uint64_t read_delta_bytes;
    uint64_t write_delta_bytes;
    uint32_t process_cpu_permille; /* fraction of total logical CPU capacity */
    uint32_t io_pressure; /* UNKNOWN unless explicitly supplied, not derived from bytes */
    uint32_t gpu_pressure; /* UNKNOWN unless explicitly supplied */
    uint32_t reserved;
    uint64_t operations;
    uint64_t process_rss_before;
    uint64_t process_rss_after;
    uint64_t process_rss_delta_abs; /* process measurement only, not runtime cost */
} plp_active_observation;

/* Optional caller-owned thermal-aware workload admission. This only gates
 * POSTLAIN-owned optional work. It never changes OS scheduling or external apps.
 * Values follow Android PowerManager ordinal thermal status (0..6). The host
 * supplies an explicit fresh observation and a workload importance class.
 */
enum { PLP_ACTIVE_WORK_CRITICAL = 1, PLP_ACTIVE_WORK_INTERACTIVE = 2,
       PLP_ACTIVE_WORK_OPTIONAL = 3 };
enum { PLP_ACTIVE_ADMIT_RUN = 1, PLP_ACTIVE_ADMIT_REDUCE = 2,
       PLP_ACTIVE_ADMIT_DEFER = 3 };
enum { PLP_ACTIVE_ADMIT_REASON_THERMAL = 1u,
       PLP_ACTIVE_ADMIT_REASON_MEMORY = 2u,
       PLP_ACTIVE_ADMIT_REASON_POWER = 4u,
       PLP_ACTIVE_ADMIT_REASON_UNKNOWN = 8u };
typedef struct plp_active_environment {
    uint32_t struct_size;
    uint32_t observed_mask; /* PLP_ACTIVE_ENV_* */
    uint32_t thermal_status; /* Android ordinal 0..6 */
    uint32_t memory_low; /* Android ActivityManager.MemoryInfo.lowMemory */
    uint32_t power_save; /* Android PowerManager.isPowerSaveMode */
    uint32_t reserved;
    uint64_t monotonic_ns; /* caller-provided monotonic timestamp */
} plp_active_environment;
enum { PLP_ACTIVE_ENV_THERMAL = 1u, PLP_ACTIVE_ENV_MEMORY = 2u,
       PLP_ACTIVE_ENV_POWER = 4u };
typedef struct plp_active_work_request {
    uint32_t struct_size;
    uint32_t importance;
    uint32_t reserved[2];
    uint64_t now_ns; /* same monotonic clock as environment */
    uint64_t max_age_ns; /* > 0; stale observations cannot authorize work */
} plp_active_work_request;
typedef struct plp_active_work_decision {
    uint32_t struct_size;
    uint32_t disposition;
    uint32_t reason_flags;
    uint32_t suggested_work_permille; /* 0..1000, advice only */
} plp_active_work_decision;
/* Returns PLF_NOT_FOUND on missing/stale thermal or memory observation without
 * modifying output. Only critical workload can continue in severe conditions;
 * optional work is deferred at Android thermal severity >= 3. */
plf_status plp_active_admit_work(const plp_active_environment* environment,
                                const plp_active_work_request* request,
                                plp_active_work_decision* out);

/* The diagnostic's executing thread is not the entire Android process.
 * This separate 1.2 schema intentionally does not mutate the v1.0 sample ABI.
 * source THREAD only means CLOCK_THREAD_CPUTIME_ID for the caller's thread.
 * A short counter interval cannot establish system-wide utilization.
 */
typedef struct plp_active_thread_sample {
    uint32_t struct_size;
    uint32_t valid;
    uint64_t monotonic_ns;
    uint64_t thread_cpu_ns;
} plp_active_thread_sample;
typedef struct plp_active_thread_delta {
    uint32_t struct_size;
    uint32_t valid;
    uint64_t elapsed_ns;
    uint64_t thread_cpu_delta_ns;
    uint32_t thread_busy_permille; /* fraction of one logical core, capped */
    uint32_t reserved;
} plp_active_thread_delta;
/* Explicit on-demand thread sampler. On non-Android returns NOT_FOUND. */
plf_status plp_active_sample_thread(plp_active_thread_sample* out);
plf_status plp_active_compute_thread_delta(
    const plp_active_thread_sample* before,
    const plp_active_thread_sample* after,
    plp_active_thread_delta* out);

/* Optional GPU diagnostic. QUERY requires only a Vulkan 1.0 physical device.
 * TRANSFER performs a tiny bounded real queue copy (not shader/graphics).
 * Timestamps, if available, measure GPU elapsed time for that copy, NOT GPU
 * utilization/frequency/energy or complete frame latency.
 * No retained device, queue, command buffers or background service. */
enum { PLP_GPU_QUERY_ONLY=0, PLP_GPU_TRANSFER=1 };
enum { PLP_GPU_TIME_UNKNOWN=0, PLP_GPU_TIME_TIMESTAMP=1 };
typedef struct plp_gpu_probe {
    uint32_t struct_size;
    uint32_t device_seen;
    uint32_t transfer_supported;
    uint32_t timestamp_supported;
    uint32_t timestamp_valid_bits;
    uint32_t fence_complete;
    uint32_t mode;
    uint32_t gpu_time_source;
    uint64_t fence_wall_ns;
    uint64_t gpu_elapsed_ns;
    uint64_t bytes_verified;
    uint32_t checksum_valid;
    uint32_t reserved;
} plp_gpu_probe;
/* On Android returns status of a real Vulkan probe. On other hosts
 * PLF_NOT_FOUND. Safe to omit transfer for thermal-admission denial.
 * Output remains unchanged on failure. */
plf_status plp_gpu_probe_android(uint32_t mode, plp_gpu_probe* out);
/* Real, bounded Vulkan 1.0 storage-buffer compute-shader diagnostic.
 * QUERY_ONLY reports Vulkan compute-queue support; RUN dispatches a validated
 * original 256-invocation shader (not a transfer masquerading as compute).
 * No retained GPU device or polling, no claimed graphics FPS/utilization/watts.
 * Out remains unchanged on error; timestamps are optional and require reset. */
enum { PLP_GPU_COMPUTE_QUERY_ONLY=0, PLP_GPU_COMPUTE_RUN=1 };
typedef struct plp_gpu_compute_probe {
    uint32_t struct_size;
    uint32_t device_seen;
    uint32_t compute_supported;
    uint32_t executed;
    uint32_t checksum_valid;
    uint32_t timestamp_supported;
    uint32_t gpu_time_source;
    uint32_t timestamp_valid_bits;
    uint64_t bytes_verified;
    uint64_t invocations_verified;
    uint64_t fence_wall_ns;
    uint64_t gpu_elapsed_ns;
} plp_gpu_compute_probe;
plf_status plp_gpu_compute_android(uint32_t mode, plp_gpu_compute_probe* out);
/* Optional 64x64 Vulkan 1.0 offscreen rasterization verification.
 * Real vertex+fragment pipeline, draw triangle, color-attachment image,
 * GPU image->host buffer copy and per-pixel RGBA8 integrity check.
 * This is NOT a swapchain, display path, FPS benchmark or GPU load sensor. */
enum { PLP_GPU_RENDER_QUERY_ONLY=0, PLP_GPU_RENDER_RUN=1 };
typedef struct plp_gpu_render_probe {
    uint32_t struct_size;
    uint32_t device_seen;
    uint32_t graphics_supported;
    uint32_t executed;
    uint32_t checksum_valid;
    uint32_t width;
    uint32_t height;
    uint32_t color_format;
    uint64_t pixels_verified;
    uint64_t bytes_verified;
    uint64_t fence_wall_ns;
} plp_gpu_render_probe;
plf_status plp_gpu_render_android(uint32_t mode, plp_gpu_render_probe* out);



/* Portable, caller-owned resource bookkeeping. Scope is explicitly owned
 * POSTLAIN allocations only, never process-wide RSS or libc unknown memory.
 * Hooks are caller-supplied measured events, no allocator interception. */
typedef struct plp_owned_memory {
    uint32_t struct_size;
    uint32_t reserved;
    uint64_t live_bytes;
    uint64_t peak_bytes;
    uint64_t successful_allocations;
    uint64_t successful_frees;
} plp_owned_memory;
plf_status plp_owned_memory_change(plp_owned_memory* state, uint64_t bytes,
                                    uint32_t allocating);

/* Owner-supplied sample interpretation only. Zero delta is valid, but not a
 * guarantee of bandwidth or system I/O pressure. */
typedef struct plp_io_window {
    uint32_t struct_size;
    uint32_t valid;
    uint64_t bytes_completed;
    uint64_t elapsed_ns;
    uint64_t bytes_per_second;
} plp_io_window;
plf_status plp_io_compute(uint64_t bytes, uint64_t elapsed_ns,
                          plp_io_window* out);

/* Opt-in Android app-private cache-file I/O smoke test. Reads/writes 64KiB
 * via public POSIX APIs. Timing includes page cache and app scheduling, NOT
 * physical storage bandwidth or fsync latency. No access outside supplied
 * caller-owned cache directory; unique temporary file always unlinked.
 * Never runs in the background or without explicit caller invocation. */
typedef struct plp_io_probe {
    uint32_t struct_size;
    uint32_t checksum_valid;
    uint64_t written_bytes;
    uint64_t read_bytes;
    uint64_t write_wall_ns;
    uint64_t read_wall_ns;
} plp_io_probe;
plf_status plp_io_probe_android(const char* app_cache_directory,plp_io_probe* out);

/* No global pressure inference. Missing counters remain absent in observed_mask.
 * On bad sizes/monotonicity, returns error without modifying *out. */
/* Public Android process sampler is explicit on demand; elsewhere returns
 * NOT_FOUND. Unavailable /proc counters are omitted from valid_mask. */
plf_status plp_active_sample_android(plp_active_sample* out);

plf_status plp_active_compute(const plp_active_sample* before,
                              const plp_active_sample* after,
                              plp_active_observation* out);

/* Optional isolated workload admission projection. The input is an already
 * validated host resource signal containing independent OS memory/thermal and
 * permission policy. This helper replaces its CPU proxy only when a complete
 * measured workload CPU interval is present, preserving all unrelated hints. */
plf_status plp_active_project_resource(const plp_active_observation* observed,
                                      const plp_resource_signal* original,
                                      plp_resource_signal* out);
#ifdef __cplusplus
}
#endif
#endif
