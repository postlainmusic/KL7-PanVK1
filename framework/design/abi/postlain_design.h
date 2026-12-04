#ifndef POSTLAIN_DESIGN_FRAMEWORK_H
#define POSTLAIN_DESIGN_FRAMEWORK_H
/* First-party visual system adapter. Style tokens map directly to the
 * existing Composition engine. This interface cannot edit protected artwork.
 */
#include "experience/composition/abi/postlain_composition.h"
#ifdef __cplusplus
extern "C" {
#endif
enum { PFDG_ABI_MAJOR=1,PFDG_ABI_MINOR=0 };
typedef struct pfdg_design pfdg_design;
typedef struct pfdg_api_v1 {
  uint32_t struct_size,major,minor;
  plf_status (*create)(pxc_runtime* borrowed,pfdg_design**);
  plf_status (*destroy_checked)(pfdg_design**);
  plf_status (*style)(pfdg_design*,const pxc_style*);
  plf_status (*visual)(pfdg_design*,const pxc_visual_profile*);
  plf_status (*motion)(pfdg_design*,pxc_motion*);
  plf_status (*cancel_motion)(pfdg_design*,uint64_t id);
  plf_status (*preferences)(pfdg_design*,const pxc_preferences*);
} pfdg_api_v1;
const pfdg_api_v1* pfdg_get_api(uint32_t major,uint32_t minimum_minor);
#ifdef __cplusplus
}
#endif
#endif
