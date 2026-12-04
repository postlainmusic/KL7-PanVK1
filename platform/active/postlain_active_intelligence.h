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
enum { PLP_ACTIVE_MAJOR = 1, PLP_ACTIVE_MINOR = 0 };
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
