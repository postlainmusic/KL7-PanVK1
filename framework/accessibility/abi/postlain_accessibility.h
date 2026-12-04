#ifndef POSTLAIN_ACCESSIBILITY_FRAMEWORK_H
#define POSTLAIN_ACCESSIBILITY_FRAMEWORK_H
#include "experience/composition/abi/postlain_composition.h"
#ifdef __cplusplus
extern "C" {
#endif
enum { PFA11Y_ABI_MAJOR=1,PFA11Y_ABI_MINOR=1 };
typedef struct pfa11y_session pfa11y_session;
typedef struct pfa11y_policy {
 uint32_t struct_size,text_scale_per_mille,high_contrast,reduce_motion;
} pfa11y_policy;
typedef struct pfa11y_api_v1 {
 uint32_t struct_size,major,minor;
 plf_status (*create)(pxc_runtime*,pfa11y_session**);
 plf_status (*destroy_checked)(pfa11y_session**);
 plf_status (*semantic)(pfa11y_session*,uint64_t,pxc_accessibility*);
 plf_status (*focus)(pfa11y_session*,uint64_t);
 plf_status (*apply_policy)(pfa11y_session*,const pfa11y_policy*);
 plf_status (*scale_text_node)(pfa11y_session*,uint64_t,float,float);
 plf_status (*policy_get)(pfa11y_session*,pfa11y_policy*);
} pfa11y_api_v1;
const pfa11y_api_v1* pfa11y_get_api(uint32_t,uint32_t);
#ifdef __cplusplus
}
#endif
#endif
