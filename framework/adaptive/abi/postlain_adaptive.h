#ifndef POSTLAIN_ADAPTIVE_FRAMEWORK_H
#define POSTLAIN_ADAPTIVE_FRAMEWORK_H
/* Host-observed and event-triggered coordinator. Controller owns policy. */
#include "framework/application/abi/postlain_application.h"
#include "framework/resource/abi/postlain_resource.h"
#include "experience/composition/abi/postlain_composition.h"
#ifdef __cplusplus
extern "C" {
#endif
enum { PFAW_ABI_MAJOR=1,PFAW_ABI_MINOR=0 };
typedef struct pfaw_coordinator pfaw_coordinator;
typedef struct pfaw_observation {
 uint32_t struct_size,reserved;
 plp_resource_signal platform;
 pxc_telemetry experience;
 uint64_t cache_budget_bytes;
 uint32_t has_experience,has_cache_budget;
} pfaw_observation;
typedef struct pfaw_verdict {
 uint32_t struct_size,applied;
 plc_resource_budget_decision controller;
 uint64_t cache_bytes_before,cache_bytes_after;
 uint32_t experience_applied,reserved;
} pfaw_verdict;
typedef struct pfaw_api_v1 {
 uint32_t struct_size,major,minor;
 plf_status (*create)(pfa_application*,pfr_cache*,pxc_runtime*,pfaw_coordinator**);
 plf_status (*destroy_checked)(pfaw_coordinator**);
 plf_status (*evaluate)(pfaw_coordinator*,const pfaw_observation*,pfaw_verdict*);
} pfaw_api_v1;
const pfaw_api_v1* pfaw_get_api(uint32_t,uint32_t);
#ifdef __cplusplus
}
#endif
#endif
