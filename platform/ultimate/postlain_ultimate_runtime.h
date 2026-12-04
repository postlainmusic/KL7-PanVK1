#ifndef POSTLAIN_ULTIMATE_RUNTIME_H
#define POSTLAIN_ULTIMATE_RUNTIME_H
#include "platform/active/postlain_active_intelligence.h"
#ifdef __cplusplus
extern "C" {
#endif
/* Versioned, caller-driven orchestration. A session is serialized by owner.
 * No polling, background threads, OS scheduler control or hidden telemetry.
 * Only explicitly measured/owned work can be budgeted and attributed.
 */
enum { PLU_MAJOR=1, PLU_MINOR=2 };
enum { PLU_WORK_CPU=1, PLU_WORK_GPU=2, PLU_WORK_IO=3, PLU_WORK_MAINTENANCE=4 };
enum { PLU_DISPATCH_RUN=1, PLU_DISPATCH_REDUCE=2, PLU_DISPATCH_DEFER=3 };
enum { PLU_EVENT_OBSERVATION=1, PLU_EVENT_FOREGROUND=2, PLU_EVENT_BACKGROUND=3,
       PLU_EVENT_SHUTDOWN=4 };
enum { PLU_REASON_UNOBSERVED=1u, PLU_REASON_THERMAL=2u, PLU_REASON_MEMORY=4u,
       PLU_REASON_POWER=8u, PLU_REASON_COOLDOWN=16u,
       PLU_REASON_BACKGROUND=32u, PLU_REASON_SHUTDOWN=64u,
       PLU_REASON_BUDGET=128u, PLU_REASON_DEADLINE=256u };
typedef struct plu_session plu_session;
typedef struct plu_config {
    uint32_t struct_size;
    uint32_t reserved;
    uint64_t observation_max_age_ns; /* caller-defined, >0 */
    uint64_t recovery_cooldown_ns; /* caller-defined, 0 allowed */
    uint64_t maximum_memory_bytes; /* explicit POSTLAIN-owned memory; 0 unlimited */
    uint32_t limit_units_per_epoch; /* 0 unlimited; >=1 when set */
    uint32_t reserved2;
} plu_config;
typedef struct plu_environment {
    uint32_t struct_size;
    uint32_t observed_mask; /* PLP_ACTIVE_ENV_* */
    uint64_t monotonic_ns; /* must use same monotonic clock as request */
    uint32_t thermal_status;
    uint32_t memory_low;
    uint32_t power_save;
    uint32_t reserved;
} plu_environment;
typedef struct plu_work {
    uint32_t struct_size;
    uint32_t kind; /* PLU_WORK_* */
    uint32_t importance; /* PLP_ACTIVE_WORK_* */
    uint32_t units; /* caller-provided nonzero abstract cost units */
    uint64_t now_ns;
    uint64_t deadline_ns; /* 0 means no deadline */
    uint64_t owned_memory_bytes; /* allocation requested before execution */
} plu_work;
typedef struct plu_decision {
    uint32_t struct_size;
    uint32_t disposition; /* PLU_DISPATCH_* */
    uint32_t quota_permille;
    uint32_t reason_flags;
    uint32_t admitted_units; /* actual units authorized for this request */
    uint32_t reserved;
    uint64_t generation;
} plu_decision;
typedef struct plu_snapshot {
    uint32_t struct_size;
    uint32_t foreground;
    uint32_t observation_valid;
    uint32_t shutdown;
    uint64_t generation;
    uint64_t accepted_events;
    uint64_t rejected_events;
    uint64_t run_count;
    uint64_t reduced_count;
    uint64_t deferred_count;
    uint64_t live_memory_bytes;
    uint64_t peak_memory_bytes;
    uint64_t work_completed_units;
    uint64_t work_failed_units;
    uint64_t last_observation_ns;
    uint64_t recovery_until_ns;
} plu_snapshot;
/* Synchronous optional-work callback. Callback must not re-enter session.
 * Execute only admitted_units of this workload. Return PLF_OK on success.
 * A DEFER decision never invokes callback.
 */
typedef plf_status (*plu_work_callback)(void* user, uint32_t authorized_units);
plf_status plu_create(const plu_config* cfg, plu_session** out);
plf_status plu_destroy(plu_session** handle); /* releases handle, does not own callbacks */
plf_status plu_observe(plu_session* s, const plu_environment* env);
plf_status plu_event(plu_session* s, uint32_t event_kind, uint64_t now_ns);
plf_status plu_decide(plu_session* s, const plu_work* req, plu_decision* out);
plf_status plu_execute(plu_session* s, const plu_work* req,
                       plu_work_callback callback, void* user, plu_decision* out);
plf_status plu_memory(plu_session* s, uint64_t bytes, uint32_t allocating);
/* Exact caller-owned heap payloads. Returns untouched *out on failure; only
 * memory allocated through plu_alloc may be released by plu_free. Payload
 * accounted, allocator metadata and external process RSS not attributed. */
plf_status plu_alloc(plu_session* s, uint64_t bytes, void** out);
plf_status plu_free(plu_session* s, void* pointer);
/* Optional session-owned scratch. The entire requested block is allocated
 * before invoking callback, and freed after callback returns (or throws).
 * The pointer is borrowed for this call ONLY; retention is forbidden.
 * Any allocation, policy denial, callback fault, or validation error is
 * reflected in the return status without leaking session-owned memory. */
typedef plf_status (*plu_buffered_callback)(void* user,uint32_t authorized_units,
                                            void* scratch,uint64_t scratch_bytes);
plf_status plu_execute_buffered(plu_session* session,const plu_work* request,
                                plu_buffered_callback callback,void* user,
                                plu_decision* out);
/* Per-invocation measurement, not system utilization. Wall timing includes
 * callback and C++ overhead. THREAD CPU is available only where the public
 * thread CPU clock succeeds. A deferred callback has zero execution time. */
enum { PLU_METRIC_WALL=1u, PLU_METRIC_THREAD_CPU=2u, PLU_METRIC_DEADLINE=4u };
typedef struct plu_execution_metrics {
    uint32_t struct_size;
    uint32_t valid_mask;
    uint32_t work_kind;
    uint32_t disposition;
    uint32_t completed_units;
    uint32_t reserved;
    uint64_t callback_wall_ns;
    uint64_t callback_thread_cpu_ns;
    uint64_t recorded_generation;
    uint32_t callback_status; /* plf_status cast, NOT_FOUND until one attempt */
    uint32_t deadline_missed; /* result observed after callback, no preemption */
} plu_execution_metrics;
plf_status plu_last_execution(plu_session* session,plu_execution_metrics* out);

plf_status plu_epoch_reset(plu_session* s, uint64_t now_ns);
plf_status plu_snapshot_state(plu_session* s, plu_snapshot* out);
#ifdef __cplusplus
}
#endif
#endif
