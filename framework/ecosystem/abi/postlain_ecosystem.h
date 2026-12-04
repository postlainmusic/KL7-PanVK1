#ifndef POSTLAIN_ECOSYSTEM_FRAMEWORK_H
#define POSTLAIN_ECOSYSTEM_FRAMEWORK_H
/* POSTLAIN Ecosystem C ABI 1.0. Explicit application-owned policy and data.
 * All callbacks borrow their inputs for the call. No worker or network.
 * Provider responses are untrusted until verified by caller-owned trust root.
 */
#include "foundation/abi/postlain_foundation.h"
#ifdef __cplusplus
extern "C" {
#endif
enum { PFE_ABI_MAJOR=1,PFE_ABI_MINOR=1,PFE_MAX_RECORDS=512,
       PFE_MAX_JOBS=128,PFE_MAX_AUDIT=256,PFE_MAX_KEY=96,
       PFE_MAX_PAYLOAD=4096,PFE_MAX_SCOPES=32 };
typedef struct pfe_ecosystem pfe_ecosystem;
enum { PFE_GROUP_IDENTITY=19,PFE_GROUP_SECURITY=20,PFE_GROUP_SYNC=21,
 PFE_GROUP_CONTENT=22,PFE_GROUP_SEARCH=23,PFE_GROUP_THEME=24,
 PFE_GROUP_INTELLIGENCE=25,PFE_GROUP_AUTOMATION=26,PFE_GROUP_CONTINUITY=27,
 PFE_GROUP_NOTIFICATION=28,PFE_GROUP_COMMUNICATION=29,
 PFE_GROUP_UPDATE=30,PFE_GROUP_EXTENSION=31,PFE_GROUP_COMMERCE=32,
 PFE_GROUP_MANAGEMENT=33 };
enum { PFE_SCOPE_PRIVATE=1u,PFE_SCOPE_USER=2u,PFE_SCOPE_DEVICE=4u,
 PFE_SCOPE_EXTERNAL=8u,PFE_SCOPE_ADMIN=16u };
enum { PFE_FLAG_ALLOW_OFFLINE=1u,PFE_FLAG_REQUIRES_APPROVAL=2u,
 PFE_FLAG_REQUIRES_NETWORK=4u,PFE_FLAG_SENSITIVE=8u };
enum { PFE_JOB_PENDING=1,PFE_JOB_COMPLETED=2,PFE_JOB_FAILED=3,
 PFE_JOB_WAIT_APPROVAL=4,PFE_JOB_CANCELLED=5 };
typedef struct pfe_config {
 uint32_t struct_size,flags;
 plf_string_view owner_id; /* account or anonymous scoped instance */
 uint32_t max_records,max_jobs,max_audit;
 uint64_t max_payload_bytes;
} pfe_config;
typedef struct pfe_record {
 uint32_t struct_size,domain;
 plf_string_view key,owner_id;
 uint32_t visibility,flags;
 uint64_t revision,updated_ns;
 const uint8_t* bytes;
 size_t byte_count;
} pfe_record;
typedef struct pfe_query {
 uint32_t struct_size,domain;
 plf_string_view prefix;
 uint32_t allowed_scopes,flags;
} pfe_query;
typedef plf_status (*pfe_record_visitor)(void*,const pfe_record*);
typedef struct pfe_action {
 uint32_t struct_size,domain,operation,flags;
 uint64_t action_id,issued_ns,required_scopes;
 uint32_t max_attempts,reserved;
 uint64_t backoff_ns;
 const uint8_t* payload;
 size_t payload_size;
} pfe_action;
typedef struct pfe_job {
 uint32_t struct_size,state,attempts,max_attempts;
 uint64_t action_id,revision,next_eligible_ns;
 plf_status last_status;
 uint32_t reserved;
} pfe_job;
typedef struct pfe_audit {
 uint32_t struct_size,domain,operation,decision;
 uint64_t action_id,timestamp_ns,revision;
 plf_status status;
 uint32_t reserved;
} pfe_audit;
typedef struct pfe_snapshot {
 uint32_t struct_size,records,jobs,audit_events;
 uint32_t pending_approvals,consent,network_available,reserved;
 uint64_t revision,owned_bytes,latest_ns;
} pfe_snapshot;
typedef struct pfe_approval {
 uint32_t struct_size,scopes;
 uint64_t action_id,issued_ns,expires_ns;
 uint32_t decision,reserved; /* 1=approve, 2=deny */
} pfe_approval;
typedef plf_status (*pfe_executor)(void*,const pfe_action*,uint8_t* response,
                                   size_t capacity,size_t* required);
typedef struct pfe_action_gate {
 uint32_t struct_size,approved_scopes,authorized,provider_verified;
 uint64_t action_id,expires_ns,now_ns;
} pfe_action_gate;
typedef struct pfe_api_v1 {
 uint32_t struct_size,major,minor;
 plf_status (*create)(const pfe_config*,pfe_ecosystem**);
 plf_status (*destroy_checked)(pfe_ecosystem**);
 plf_status (*set_consent)(pfe_ecosystem*,uint32_t enabled);
 plf_status (*set_network)(pfe_ecosystem*,uint32_t available);
 plf_status (*set_scopes)(pfe_ecosystem*,uint32_t granted);
 plf_status (*put)(pfe_ecosystem*,const pfe_record*,uint64_t expected_revision,
                   uint64_t* resulting_revision);
 plf_status (*erase)(pfe_ecosystem*,uint32_t domain,plf_string_view key,
                     uint64_t expected_revision);
 plf_status (*get)(pfe_ecosystem*,uint32_t domain,plf_string_view key,
                   uint32_t requested_scopes,uint8_t* dest,size_t capacity,
                   size_t* required,pfe_record* metadata);
 plf_status (*enumerate)(pfe_ecosystem*,const pfe_query*,pfe_record_visitor,void*);
 plf_status (*enqueue)(pfe_ecosystem*,const pfe_action*);
 plf_status (*approve)(pfe_ecosystem*,const pfe_approval*);
 plf_status (*execute_one)(pfe_ecosystem*,uint64_t action_id,uint64_t now_ns,
                           pfe_executor,void*);
 plf_status (*cancel)(pfe_ecosystem*,uint64_t action_id);
 plf_status (*job)(pfe_ecosystem*,uint64_t action_id,pfe_job*);
 plf_status (*audit)(pfe_ecosystem*,uint64_t ordinal,pfe_audit*);
 plf_status (*snapshot)(pfe_ecosystem*,pfe_snapshot*);
 /* ABI 1.1: approval must originate from an actual trusted app/backend
  * capability grant, never a self-set client permission. */
 plf_status (*approve_verified)(pfe_ecosystem*,const pfe_action_gate*);
 plf_status (*retry_decision)(pfe_ecosystem*,uint64_t action_id,
                              uint64_t now_ns,pfe_job*);
} pfe_api_v1;
const pfe_api_v1* pfe_get_api(uint32_t major,uint32_t minor);
#ifdef __cplusplus
}
#endif
#endif
