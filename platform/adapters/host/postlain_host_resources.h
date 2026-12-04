#ifndef POSTLAIN_HOST_RESOURCE_OBSERVATION_H
#define POSTLAIN_HOST_RESOURCE_OBSERVATION_H
#include "platform/abi/postlain_platform.h"
#ifdef __cplusplus
extern "C" {
#endif
/* Explicit one-shot public-OS resource samples, never CPU/GPU load or a
 * system governor control. UNKNOWN fields remain absent from known_mask.
 * This does not auto-subscribe to OS thermal events; on Android, use the
 * public PowerManager/ActivityManager Java event gateway instead. */
enum { PLP_HOST_MEM_AVAILABLE=1u, PLP_HOST_MEM_TOTAL=2u,
       PLP_HOST_BATTERY_PERCENT=4u };
enum { PLP_HOST_SOURCE_UNKNOWN=0, PLP_HOST_SOURCE_WINDOWS=1,
       PLP_HOST_SOURCE_PROCFS=2, PLP_HOST_SOURCE_MACH=3 };
typedef struct plp_host_resource_sample {
    uint32_t struct_size;
    uint32_t known_mask;
    uint32_t source;
    uint32_t reserved;
    uint64_t observed_monotonic_ns;
    uint64_t available_memory_bytes;
    uint64_t physical_memory_bytes;
    uint32_t battery_percent_permille;
    uint32_t reserved2;
} plp_host_resource_sample;
plf_status plp_host_sample_resources(plp_host_resource_sample* out);
#ifdef __cplusplus
}
#endif
#endif
