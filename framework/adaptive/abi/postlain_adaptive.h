#ifndef POSTLAIN_ADAPTIVE_FRAMEWORK_H
#define POSTLAIN_ADAPTIVE_FRAMEWORK_H
/* Host-observed and event-triggered coordinator. Controller owns policy. */
#include "framework/application/abi/postlain_application.h"
#include "framework/resource/abi/postlain_resource.h"
#include "experience/composition/abi/postlain_composition.h"
#ifdef __cplusplus
extern "C" {
#endif
enum { PFAW_ABI_MAJOR=1,PFAW_ABI_MINOR=1 };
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
typedef struct pfaw_device_profile {
  uint32_t struct_size;
  plp_device_info actual;
  plp_feature_result feature;
  uint64_t generation;
} pfaw_device_profile;
typedef struct pfaw_metrics {
  uint32_t struct_size,reserved;
  uint64_t observation_count,last_generation;
  uint64_t cache_bytes_after;
  plc_resource_budget_decision last_budget;
} pfaw_metrics;
typedef struct pfaw_api_v1 {
 uint32_t struct_size,major,minor;
 plf_status (*create)(pfa_application*,pfr_cache*,pxc_runtime*,pfaw_coordinator**);
 plf_status (*destroy_checked)(pfaw_coordinator**);
 plf_status (*evaluate)(pfaw_coordinator*,const pfaw_observation*,pfaw_verdict*);
 plf_status (*device_profile)(pfaw_coordinator*,uint64_t,pfaw_device_profile*);
 plf_status (*metrics)(pfaw_coordinator*,pfaw_metrics*);
} pfaw_api_v1;
const pfaw_api_v1* pfaw_get_api(uint32_t,uint32_t);
#ifdef __cplusplus
}
#endif
#endif
