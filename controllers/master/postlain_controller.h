#ifndef POSTLAIN_CONTROLLER_API_H
#define POSTLAIN_CONTROLLER_API_H

#include "contracts/modules/postlain_module.h"
#include "controllers/resource/postlain_resource.h"
#include "controllers/lifecycle/postlain_recovery.h"

#ifdef __cplusplus
extern "C" {
#endif

enum { PLC_ABI_MAJOR = 1, PLC_ABI_MINOR = 6 };
typedef struct plc_controller plc_controller;

/* On-demand snapshot; no background metrics collector. */
typedef struct plc_controller_snapshot {
    uint32_t struct_size;
    uint32_t registered_modules;
    uint32_t active_modules;
    uint32_t live_foundation_workers;
    uint64_t capabilities;
    uint64_t registry_generation;
    uint32_t foundation_lifecycle;
    uint32_t reserved;
} plc_controller_snapshot;

/* Observe/reconcile is externally triggered; repeated generations are cached.
 * No sampling, polling, clock reading, network, or dedicated Controller worker. */
typedef struct plc_controller_observation {
    uint32_t struct_size;
    uint32_t foreground;
    uint32_t latency_sensitive;
    uint32_t keep_background;
    uint64_t generation;
    uint64_t now_tick;
    uint32_t cpu_pressure;
    uint32_t memory_pressure;
    uint32_t thermal_pressure;
    uint32_t queue_pressure;
    uint32_t max_workers;
    uint32_t max_pending;
    uint32_t feedback_alpha;
    uint32_t enable_below;
    uint32_t disable_above;
    uint32_t reserved;
    uint64_t cooldown_ticks;
    uint64_t required_capabilities;
    plc_policy_request policy;
} plc_controller_observation;
typedef struct plc_controller_adaptation {
    uint32_t struct_size;
    uint32_t applied;
    uint32_t smoothed_pressure;
    uint32_t predicted_pressure;
    plc_resource_budget_decision budget;
} plc_controller_adaptation;

typedef struct plc_api_v1 {
    uint32_t struct_size;
    uint32_t major;
    uint32_t minor;
    plf_status (*create)(uint64_t capabilities, plc_controller** out);
    void (*destroy)(plc_controller* controller); /* legacy blocking cleanup */
    plf_status (*register_module)(plc_controller* controller, const plm_module_descriptor* module);
    plf_status (*activate_all)(plc_controller* controller);
    plf_status (*stop_all)(plc_controller* controller);
    plf_status (*get_state)(plc_controller* controller, plf_string_view module_id, plm_module_state* out);
    size_t (*registered_count)(plc_controller* controller);
    /* ABI 1.1 append-only. Operations fail fast with INVALID_STATE if another operation is in progress.
     * Deadline bounds Foundation waits, not arbitrary user callback execution. */
    plf_status (*activate_one)(plc_controller* controller, plf_string_view module_id);
    plf_status (*stop_one)(plc_controller* controller, plf_string_view module_id);
    plf_status (*set_capabilities)(plc_controller* controller, uint64_t capabilities);
    plf_status (*apply_budget)(plc_controller* controller, const plc_resource_budget_decision* budget);
    plf_status (*snapshot)(plc_controller* controller, plc_controller_snapshot* out);
    plf_status (*stop_all_for)(plc_controller* controller, uint32_t timeout_ms);
    plf_status (*destroy_checked)(plc_controller** controller, uint32_t timeout_ms);
    plf_status (*reconcile)(plc_controller* controller, const plc_controller_observation* observation,
                            plc_controller_adaptation* decision);
    /* ABI 1.2 append-only: callbacks are optional ABI 1.1 module descriptor
     * suffix; recover is event-triggered with caller-owned retry clock/state. */
    plf_status (*suspend_one)(plc_controller* controller, plf_string_view module_id);
    plf_status (*resume_one)(plc_controller* controller, plf_string_view module_id);
    plf_status (*recover_one)(plc_controller* controller, plf_string_view module_id,
                              const plc_recovery_request* request, plc_recovery_decision* decision);
    /* ABI 1.3: externally observed, generation-tagged effective capabilities.
     * Unknown hardware/OS/permission/runtime bits are never assumed available.
     * The caller owns probes and notifications; Master adds no polling. */
    plf_status (*ingest_capabilities)(plc_controller* controller,
                                      const plc_capability_snapshot* observed);
    plf_status (*get_capability_snapshot)(plc_controller* controller,
                                          plc_capability_snapshot* out);
    /* ABI 1.4: bounded selective stop. Deadline covers Foundation quiescence
     * waits, never arbitrary module callbacks. A timeout retains ownership. */
    plf_status (*stop_one_for)(plc_controller* controller,
                               plf_string_view module_id, uint32_t timeout_ms);
    /* ABI 1.5: explicit opt-in concurrent independent module activation.
     * Uses only currently approved Foundation workers/queue budget. Caller
     * guarantees callback thread safety across independent modules. Default
     * activate_all and all legacy consumers remain sequential. */
    plf_status (*activate_all_parallel)(plc_controller* controller,
                                        uint32_t max_parallelism);
    /* ABI 1.6: hot-unregister after quiescence, returns INVALID_STATE while a
     * required consumer remains registered. Stop/shutdown failures retain the
     * module for a later cleanup retry. Optional consumers remain usable. */
    plf_status (*unregister_module)(plc_controller* controller, plf_string_view module_id);
} plc_api_v1;

const plc_api_v1* plc_get_api(uint32_t requested_major, uint32_t minimum_minor);
#ifdef __cplusplus
}
#endif
#endif
