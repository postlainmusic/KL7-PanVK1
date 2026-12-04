#ifndef POSTLAIN_RELIABILITY_FRAMEWORK_H
#define POSTLAIN_RELIABILITY_FRAMEWORK_H

/* Event-driven service fault registry, reusing Controller-owned pure retry
 * policy. Does not promise isolation of same-process crashes, execute retries,
 * launch workers, or bypass authorization. Caller supplies monotonic ticks.
 */
#include "controllers/lifecycle/postlain_recovery.h"
#ifdef __cplusplus
extern "C" {
#endif
enum { PFX_ABI_MAJOR=1, PFX_ABI_MINOR=0, PFX_MAX_CIRCUITS=64,
       PFX_MAX_NAME_BYTES=96 };
typedef struct pfx_reliability pfx_reliability;
typedef struct pfx_service_policy {
    uint32_t struct_size, max_attempts;
    plf_string_view service;
    uint64_t base_backoff_ticks, max_backoff_ticks;
} pfx_service_policy;
typedef struct pfx_service_snapshot {
    uint32_t struct_size, attempts, last_status, reserved;
    uint64_t last_failure_tick, total_failures, total_recoveries;
} pfx_service_snapshot;
typedef struct pfx_api_v1 {
    uint32_t struct_size, major, minor;
    plf_status (*create)(pfx_reliability**);
    plf_status (*destroy_checked)(pfx_reliability**);
    plf_status (*register_service)(pfx_reliability*,const pfx_service_policy*);
    plf_status (*record_failure)(pfx_reliability*,plf_string_view service,
                                 plf_status error,uint64_t monotonic_tick);
    plf_status (*record_success)(pfx_reliability*,plf_string_view service);
    plf_status (*decide)(pfx_reliability*,plf_string_view service,
                         uint64_t monotonic_tick,uint32_t safety_allowed,
                         uint32_t dependencies_ready,plc_recovery_decision*);
    plf_status (*snapshot)(pfx_reliability*,plf_string_view service,
                            pfx_service_snapshot*);
} pfx_api_v1;
const pfx_api_v1* pfx_get_api(uint32_t major,uint32_t minimum_minor);
#ifdef __cplusplus
}
#endif
#endif
