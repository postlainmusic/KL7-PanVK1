#ifndef POSTLAIN_DESIGN_FRAMEWORK_H
#define POSTLAIN_DESIGN_FRAMEWORK_H
/* First-party visual system adapter. Style tokens map directly to the
 * existing Composition engine. This interface cannot edit protected artwork.
 */
#include "experience/composition/abi/postlain_composition.h"
#ifdef __cplusplus
extern "C" {
#endif
enum { PFDG_ABI_MAJOR=1,PFDG_ABI_MINOR=1 };
typedef struct pfdg_design pfdg_design;
enum { PFDG_ELEMENT_PANEL=1,PFDG_ELEMENT_BUTTON=2,PFDG_ELEMENT_LABEL=3 };
typedef struct pfdg_brand_token {
    uint32_t struct_size,reserved;
    uint64_t immutable_asset_id;
    uint32_t rgba_accent,rgba_surface;
    uint32_t metal_intensity_per_mille,animation_per_mille;
} pfdg_brand_token;
typedef struct pfdg_primitive {
    uint32_t struct_size,kind,style_id,flags;
    uint64_t parent;
    float x,y,width,height;
    plf_string_view label;
} pfdg_primitive;
typedef struct pfdg_api_v1 {
  uint32_t struct_size,major,minor;
  plf_status (*create)(pxc_runtime* borrowed,pfdg_design**);
  plf_status (*destroy_checked)(pfdg_design**);
  plf_status (*style)(pfdg_design*,const pxc_style*);
  plf_status (*visual)(pfdg_design*,const pxc_visual_profile*);
  plf_status (*motion)(pfdg_design*,pxc_motion*);
  plf_status (*cancel_motion)(pfdg_design*,uint64_t id);
  plf_status (*preferences)(pfdg_design*,const pxc_preferences*);
  /* ABI 1.1: immutable protected asset reference; does not change logo. */
  plf_status (*set_brand)(pfdg_design*,const pfdg_brand_token*);
  plf_status (*get_brand)(pfdg_design*,pfdg_brand_token*);
  plf_status (*primitive)(pfdg_design*,const pfdg_primitive*,uint64_t*);
} pfdg_api_v1;
const pfdg_api_v1* pfdg_get_api(uint32_t major,uint32_t minimum_minor);
#ifdef __cplusplus
}
#endif
#endif
