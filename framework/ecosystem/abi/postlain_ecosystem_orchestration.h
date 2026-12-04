#ifndef POSTLAIN_ECOSYSTEM_ORCHESTRATION_H
#define POSTLAIN_ECOSYSTEM_ORCHESTRATION_H
#include "framework/ecosystem/abi/postlain_ecosystem.h"
#include "framework/ecosystem/abi/postlain_ecosystem_local.h"
#ifdef __cplusplus
extern "C" {
#endif
enum { PFEO_ABI_MAJOR=1,PFEO_ABI_MINOR=0,PFEO_MAX_DELTAS=128,
       PFEO_MAX_POLICIES=64 };
typedef struct pfeo_orchestrator pfeo_orchestrator;
typedef struct pfeo_delta {
 uint32_t struct_size,category,operation,privacy_class;
 uint64_t id,base_revision,updated_revision,created_ns;
 uint32_t encrypted,authorized;
} pfeo_delta;
typedef struct pfeo_policy {
 uint32_t struct_size,priority,flags,reserved;
 uint64_t rule_id,event_id,required_capabilities;
 uint32_t action_code,explanation_code;
 uint64_t max_cost_minor_units;
} pfeo_policy;
typedef struct pfeo_decision {
 uint32_t struct_size,status,action_code,explanation_code;
 uint64_t rule_id,event_id,required_cost_minor_units;
} pfeo_decision;
enum { PFEO_DECISION_ALLOW=1,PFEO_DECISION_DENY=2,
       PFEO_DECISION_REQUIRE_APPROVAL=3 };
typedef struct pfeo_api_v1 {
 uint32_t struct_size,major,minor;
 plf_status (*create)(pfeo_orchestrator**);
 plf_status (*destroy_checked)(pfeo_orchestrator**);
 plf_status (*delta_add)(pfeo_orchestrator*,const pfeo_delta*);
 plf_status (*delta_next)(pfeo_orchestrator*,uint32_t consent,uint32_t network,
                          pfeo_delta*);
 plf_status (*delta_ack)(pfeo_orchestrator*,uint64_t id,uint64_t server_revision);
 plf_status (*delta_reject)(pfeo_orchestrator*,uint64_t id);
 plf_status (*policy_register)(pfeo_orchestrator*,const pfeo_policy*);
 plf_status (*decide)(pfeo_orchestrator*,uint64_t event_id,uint64_t observed_caps,
                       uint64_t allowed_cost_minor_units,pfeo_decision*);
} pfeo_api_v1;
const pfeo_api_v1* pfeo_get_api(uint32_t,uint32_t);
#ifdef __cplusplus
}
#endif
#endif
