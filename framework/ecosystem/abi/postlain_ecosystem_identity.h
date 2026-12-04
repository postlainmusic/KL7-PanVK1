#ifndef POSTLAIN_ECOSYSTEM_IDENTITY_H
#define POSTLAIN_ECOSYSTEM_IDENTITY_H
#include "framework/ecosystem/abi/postlain_ecosystem_trust.h"
#ifdef __cplusplus
extern "C" {
#endif
enum { PFEI_ABI_MAJOR=1,PFEI_ABI_MINOR=0,PFEI_MAX_AUDIT=64,
       PFEI_MAX_USERNAME=32 };
typedef struct pfei_identity pfei_identity;
typedef struct pfei_enrollment {
 uint32_t struct_size,verified,immutable,reserved;
 plf_string_view username,subject;
 uint64_t server_revision;
} pfei_enrollment;
typedef struct pfei_handoff {
 uint32_t struct_size,verified,guest_mode,platform_id;
 uint64_t source_device,target_device,expires_ns,server_revision;
} pfei_handoff;
typedef struct pfei_recovery {
 uint32_t struct_size,kind,approved,verified;
 uint64_t subject_id,server_revision,occurred_ns;
} pfei_recovery;
typedef struct pfei_audit {
 uint32_t struct_size,operation,decision,reserved;
 uint64_t revision,occurred_ns,subject_id;
} pfei_audit;
typedef struct pfei_api_v1 {
 uint32_t struct_size,major,minor;
 plf_status (*create)(pfei_identity**);
 plf_status (*destroy_checked)(pfei_identity**);
 plf_status (*enroll)(pfei_identity*,const pfei_enrollment*);
 plf_status (*username)(pfei_identity*,char*,size_t,size_t*);
 plf_status (*handoff)(pfei_identity*,const pfei_handoff*,uint64_t now_ns);
 plf_status (*recover)(pfei_identity*,const pfei_recovery*);
 plf_status (*audit)(pfei_identity*,uint64_t ordinal,pfei_audit*);
} pfei_api_v1;
const pfei_api_v1* pfei_get_api(uint32_t,uint32_t);
#ifdef __cplusplus
}
#endif
#endif
