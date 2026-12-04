#ifndef POSTLAIN_RESOURCE_CONTROLLER_H
#define POSTLAIN_RESOURCE_CONTROLLER_H

#include "controllers/policy/postlain_policy.h"
#include "controllers/capability/postlain_capability.h"
#ifdef __cplusplus
extern "C" {
#endif

enum { PLC_RESOURCE_INELIGIBLE = 0, PLC_RESOURCE_ELIGIBLE = 1 };
enum { PLC_RESOURCE_BACKGROUND = 1, PLC_RESOURCE_FOREGROUND = 2 };
/* Advisory only; no authority over unrelated processes or OS scheduling. */
typedef struct plc_resource_request {
    uint32_t struct_size;
    uint64_t available_capabilities;
    uint64_t required_capabilities;
    uint32_t foreground;
    uint32_t keep_background;
    plc_policy_request policy;
} plc_resource_request;
typedef struct plc_resource_decision {
    uint32_t struct_size;
    uint32_t eligible;
    uint32_t priority;
    uint32_t policy_source;
    uint64_t missing_capabilities;
    uint32_t keep_background;
} plc_resource_decision;
plf_status plc_resource_plan(const plc_resource_request* request,
                             plc_resource_decision* decision);

/* Explicit workload budget. All pressures are 0..1000 (per mille).
 * Evaluation is O(1), stateless, allocation-free, and invoked on demand.
 * Worker limits are only hints until applied to Foundation through Master. */
typedef struct plc_resource_budget_request {
    uint32_t struct_size;
    uint32_t foreground;
    uint32_t latency_sensitive;
    uint32_t keep_background;
    uint32_t cpu_pressure;
    uint32_t memory_pressure;
    uint32_t thermal_pressure;
    uint32_t queue_pressure;
    uint32_t max_workers;
    uint32_t max_pending;
    uint64_t available_capabilities;
    uint64_t required_capabilities;
    plc_policy_request policy;
} plc_resource_budget_request;
enum { PLC_RESOURCE_REASON_NONE = 0, PLC_RESOURCE_REASON_CAPABILITY = 1,
       PLC_RESOURCE_REASON_POLICY = 2, PLC_RESOURCE_REASON_PRESSURE = 4,
       PLC_RESOURCE_REASON_THERMAL = 8 };
typedef struct plc_resource_budget_decision {
    uint32_t struct_size;
    uint32_t eligible;
    uint32_t priority; /* 0 none, otherwise Foundation priority 0..3 */
    uint32_t worker_limit;
    uint32_t max_pending;
    uint32_t reason_flags;
    uint32_t policy_source;
    uint32_t keep_background;
    uint64_t missing_capabilities;
} plc_resource_budget_decision;
plf_status plc_resource_budget_evaluate(const plc_resource_budget_request* request,
                                        plc_resource_budget_decision* decision);
#ifdef __cplusplus
}
#endif
#endif
