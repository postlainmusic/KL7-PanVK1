#ifndef POSTLAIN_ECOSYSTEM_SOCIAL_H
#define POSTLAIN_ECOSYSTEM_SOCIAL_H
#include "framework/ecosystem/abi/postlain_ecosystem.h"
#ifdef __cplusplus
extern "C" {
#endif
enum { PFES_ABI_MAJOR=1,PFES_ABI_MINOR=0,PFES_MAX_PEERS=64,
       PFES_MAX_HANDOFFS=32 };
typedef struct pfes_social pfes_social;
typedef struct pfes_peer {
 uint32_t struct_size,flags;
 uint64_t id,capabilities,session_id,expires_ns;
 uint32_t presence,consent;
} pfes_peer;
enum { PFES_PEER_OFFLINE=0,PFES_PEER_AVAILABLE=1,
       PFES_PEER_BUSY=2 };
typedef struct pfes_handoff {
 uint32_t struct_size,permission,source_platform,target_platform;
 uint64_t peer_id,session_id,capabilities,expiry_ns;
 uint32_t requires_confirmation,accepted;
} pfes_handoff;
enum { PFES_PERMISSION_VIEW=1,PFES_PERMISSION_CONTROL=2 };
typedef struct pfes_api_v1 {
 uint32_t struct_size,major,minor;
 plf_status (*create)(pfes_social**);
 plf_status (*destroy_checked)(pfes_social**);
 plf_status (*peer_update)(pfes_social*,const pfes_peer*);
 plf_status (*peer_remove)(pfes_social*,uint64_t peer_id);
 plf_status (*peer)(pfes_social*,uint64_t peer_id,pfes_peer*);
 plf_status (*handoff_offer)(pfes_social*,const pfes_handoff*);
 plf_status (*handoff_accept)(pfes_social*,uint64_t session_id,
                               uint64_t peer_id,uint64_t now_ns);
 plf_status (*handoff_get)(pfes_social*,uint64_t session_id,pfes_handoff*);
 plf_status (*handoff_revoke)(pfes_social*,uint64_t session_id);
} pfes_api_v1;
const pfes_api_v1* pfes_get_api(uint32_t,uint32_t);
#ifdef __cplusplus
}
#endif
#endif
