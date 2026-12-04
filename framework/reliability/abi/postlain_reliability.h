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
enum { PFX_ABI_MAJOR=1, PFX_ABI_MINOR=1, PFX_MAX_CIRCUITS=64,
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
typedef struct pfx_diagnostic {
    uint32_t struct_size,category,code,privacy_class;
    uint64_t timestamp_ns,correlation_id;
    plf_string_view category_name; /* borrowed for synchronous ingestion */
} pfx_diagnostic;
enum { PFX_PRIVACY_PUBLIC=0,PFX_PRIVACY_PRIVATE=1,PFX_PRIVACY_SECRET=2 };
typedef struct pfx_log_snapshot {
    uint32_t struct_size,total_events,stored_events,dropped_events;
    uint64_t latest_timestamp_ns;
} pfx_log_snapshot;
typedef void (*pfx_safe_mode_handler)(void* user,uint32_t active);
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
    /* ABI 1.1 append-only. Safe-mode is a bounded opt-in host callback,
     * not an OS process manager, and never enabled without a real fault. */
    plf_status (*log)(pfx_reliability*,const pfx_diagnostic*);
    plf_status (*log_snapshot)(pfx_reliability*,pfx_log_snapshot*);
    plf_status (*safe_mode)(pfx_reliability*,uint32_t enable,
                           pfx_safe_mode_handler,void* user);
    plf_status (*safe_mode_get)(pfx_reliability*,uint32_t*);
    /* Fault-injection solely reports a caller-authorized synthetic failure
     * to this registry. It does not crash, alter memory or replace OS signals. */
    plf_status (*inject_failure)(pfx_reliability*,plf_string_view service,
                                  plf_status error,uint64_t timestamp_ns,
                                  uint32_t explicit_authorization);
} pfx_api_v1;
const pfx_api_v1* pfx_get_api(uint32_t major,uint32_t minimum_minor);
#ifdef __cplusplus
}
#endif
#endif
