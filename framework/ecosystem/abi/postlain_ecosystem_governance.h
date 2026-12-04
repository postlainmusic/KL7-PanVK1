#ifndef POSTLAIN_ECOSYSTEM_GOVERNANCE_H
#define POSTLAIN_ECOSYSTEM_GOVERNANCE_H
#include "framework/ecosystem/abi/postlain_ecosystem.h"
#ifdef __cplusplus
extern "C" {
#endif
enum { PFEG_ABI_MAJOR=1,PFEG_ABI_MINOR=0,PFEG_MAX_LEDGER=256,
       PFEG_MAX_REQUESTS=64,PFEG_MAX_EVENTS=256 };
typedef struct pfeg_governance pfeg_governance;
enum { PFEG_SANDBOX=1,PFEG_PRODUCTION=2 };
enum { PFEG_ROLE_READER=1,PFEG_ROLE_OPERATOR=2,PFEG_ROLE_APPROVER=4,
       PFEG_ROLE_ADMIN=8 };
typedef struct pfeg_payment {
 uint32_t struct_size,environment,kind,flags;
 uint64_t id,reference_id,product_id,subject_id,issued_ns;
 int64_t minor_units;
 uint32_t currency_code,provider_approved;
} pfeg_payment;
enum { PFEG_CHARGE=1,PFEG_REFUND=2,PFEG_GIFT=3,PFEG_REWARD=4 };
typedef struct pfeg_ledger_result {
 uint32_t struct_size,status,entries,reserved;
 int64_t net_minor_units;
 uint64_t last_id;
} pfeg_ledger_result;
typedef struct pfeg_management_action {
 uint32_t struct_size,required_roles,flags,approved;
 uint64_t id,subject_id,expires_ns,created_ns;
 uint32_t operation,privacy_class;
} pfeg_management_action;
typedef struct pfeg_management_audit {
 uint32_t struct_size,operation,decision,actor_roles;
 uint64_t action_id,actor_id,occurred_ns;
} pfeg_management_audit;
typedef struct pfeg_api_v1 {
 uint32_t struct_size,major,minor;
 plf_status (*create)(pfeg_governance**);
 plf_status (*destroy_checked)(pfeg_governance**);
 plf_status (*ledger_apply)(pfeg_governance*,const pfeg_payment*);
 plf_status (*ledger_snapshot)(pfeg_governance*,pfeg_ledger_result*);
 plf_status (*management_request)(pfeg_governance*,const pfeg_management_action*);
 plf_status (*management_approve)(pfeg_governance*,uint64_t action_id,
                                  uint64_t actor_id,uint32_t actual_roles,
                                  uint64_t now_ns);
 plf_status (*management_check)(pfeg_governance*,uint64_t action_id,
                                uint32_t required_roles,uint64_t now_ns);
 plf_status (*management_audit)(pfeg_governance*,uint64_t ordinal,
                                pfeg_management_audit*);
} pfeg_api_v1;
const pfeg_api_v1* pfeg_get_api(uint32_t,uint32_t);
#ifdef __cplusplus
}
#endif
#endif
