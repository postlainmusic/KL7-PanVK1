#ifndef POSTLAIN_ECOSYSTEM_TRUST_H
#define POSTLAIN_ECOSYSTEM_TRUST_H
/* Security gates never interpret unsigned local records as authenticated.
 * Transport/crypto are injected from a real approved provider. */
#include "framework/ecosystem/abi/postlain_ecosystem.h"
#ifdef __cplusplus
extern "C" {
#endif
enum { PFET_ABI_MAJOR=1,PFET_ABI_MINOR=0,PFET_MAX_DEVICES=8,
       PFET_MAX_SYNC_ITEMS=128,PFET_MAX_APPROVALS=32 };
typedef struct pfet_trust pfet_trust;
typedef struct pfet_verified {
 uint32_t struct_size,kind,server_verified,reserved;
 uint64_t issued_ns,expires_ns,revision,device_id;
 plf_string_view subject; /* validated and copied in owner memory */
 uint32_t tier,scope;
} pfet_verified;
enum { PFET_KIND_SESSION=1,PFET_KIND_ENTITLEMENT=2,
       PFET_KIND_DEVICE_LEASE=3 };
enum { PFET_TIER_FREE=0,PFET_TIER_PLUS=1,PFET_TIER_PRO=2,
       PFET_TIER_ELITE=3,PFET_TIER_LIFETIME=4 };
typedef struct pfet_provider {
 uint32_t struct_size,flags;
 void* user;
 /* Provider must independently verify cryptographic signature, token
  * issuer, audience, subject, expiry and revocation. A client-only YES
  * callback is not considered production verification. */
 plf_status (*verify)(void*,const uint8_t*,size_t,uint32_t kind,
                      pfet_verified* trusted_out);
 /* OS secure storage must provide authenticated encryption at rest. */
 plf_status (*seal)(void*,const uint8_t*,size_t,uint8_t*,size_t,size_t*);
 plf_status (*open)(void*,const uint8_t*,size_t,uint8_t*,size_t,size_t*);
} pfet_provider;
typedef struct pfet_identity {
 uint32_t struct_size,tier,authenticated,device_count;
 uint64_t expires_ns,revision;
 char subject[PFE_MAX_KEY+1];
} pfet_identity;
typedef struct pfet_sync_change {
 uint32_t struct_size,category,operation,flags;
 uint64_t id,base_revision,local_revision,remote_revision;
} pfet_sync_change;
enum { PFET_SYNC_UPSERT=1,PFET_SYNC_DELETE=2 };
typedef struct pfet_sync_result {
 uint32_t struct_size,status;
 uint64_t id,revision;
} pfet_sync_result;
enum { PFET_SYNC_APPLIED=1,PFET_SYNC_CONFLICT=2,
       PFET_SYNC_REJECTED=3 };
typedef struct pfet_api_v1 {
 uint32_t struct_size,major,minor;
 plf_status (*create)(const pfet_provider*,pfet_trust**);
 plf_status (*destroy_checked)(pfet_trust**);
 plf_status (*accept)(pfet_trust*,const uint8_t* signed_blob,size_t,
                      uint32_t kind,uint64_t observed_now);
 plf_status (*revoke)(pfet_trust*,uint64_t actual_server_revision);
 plf_status (*identity)(pfet_trust*,uint64_t now,pfet_identity*);
 plf_status (*offline_available)(pfet_trust*,uint64_t now,uint32_t* allowed);
 plf_status (*secure_seal)(pfet_trust*,const uint8_t*,size_t,uint8_t*,size_t,size_t*);
 plf_status (*secure_open)(pfet_trust*,const uint8_t*,size_t,uint8_t*,size_t,size_t*);
 plf_status (*sync_merge)(pfet_trust*,const pfet_sync_change*,pfet_sync_result*);
} pfet_api_v1;
const pfet_api_v1* pfet_get_api(uint32_t,uint32_t);
#ifdef __cplusplus
}
#endif
#endif
