#ifndef POSTLAIN_RESOURCE_CONTROLLER_H
#define POSTLAIN_RESOURCE_CONTROLLER_H

#include "controllers/policy/postlain_policy.h"
#include "controllers/capability/postlain_capability.h"
#ifdef __cplusplus
extern "C" {
#endif

enum { PLC_RESOURCE_INELIGIBLE = 0, PLC_RESOURCE_ELIGIBLE = 1 };
enum { PLC_RESOURCE_BACKGROUND = 1, PLC_RESOURCE_FOREGROUND = 2 };
/* Advisory only: callers must not force-stop user background work on this result. */
typedef struct plc_resource_request {
    uint32_t struct_size;
    uint64_t available_capabilities;
    uint64_t required_capabilities;
    uint32_t foreground;
    uint32_t keep_background; /* explicit user concurrency preference */
    plc_policy_request policy;
} plc_resource_request;

typedef struct plc_resource_decision {
    uint32_t struct_size;
    uint32_t eligible;
    uint32_t priority; /* 0 none; 1 background; 2 foreground */
    uint32_t policy_source;
    uint64_t missing_capabilities;
    uint32_t keep_background;
} plc_resource_decision;

plf_status plc_resource_plan(const plc_resource_request* request,
                             plc_resource_decision* decision);
#ifdef __cplusplus
}
#endif
#endif
