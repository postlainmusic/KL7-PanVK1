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
enum { PLP_ACTIVE_MAJOR = 1, PLP_ACTIVE_MINOR = 2 };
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
