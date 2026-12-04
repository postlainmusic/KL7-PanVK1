#ifndef POSTLAIN_INTERACTION_FRAMEWORK_H
#define POSTLAIN_INTERACTION_FRAMEWORK_H
/* Native input normalization and capability-aware controller profile
 * translation. Actual focus/action dispatch stays in Composition Runtime.
 * Host provides monotonic timestamps. No new input queue or poller.
 */
#include "experience/composition/abi/postlain_composition.h"
#ifdef __cplusplus
extern "C" {
#endif
enum { PFI_INPUT_ABI_MAJOR=1,PFI_INPUT_ABI_MINOR=0,
       PFI_INPUT_MAX_MAPS=96 };
typedef struct pfi_input pfi_input;
enum { PFI_INPUT_TOUCH=1,PFI_INPUT_MOUSE=2,PFI_INPUT_KEYBOARD=3,
       PFI_INPUT_GAMEPAD=4 };
typedef struct pfi_input_event {
  uint32_t struct_size,device_kind,code,action;
  uint64_t timestamp_ns;
  float x,y;
  int64_t value;
} pfi_input_event;
typedef struct pfi_input_profile {
  uint32_t struct_size,source_code,mapped_code,deadzone_per_mille;
} pfi_input_profile;
typedef struct pfi_input_snapshot {
  uint32_t struct_size,current_device,registered_remaps,reserved;
  uint64_t accepted,rejected,latest_timestamp_ns;
} pfi_input_snapshot;
typedef struct pfi_input_api_v1 {
  uint32_t struct_size,major,minor;
  plf_status (*create)(pxc_runtime* borrowed,pfi_input**);
  plf_status (*destroy_checked)(pfi_input**);
  plf_status (*remap)(pfi_input*,const pfi_input_profile*);
  plf_status (*dispatch)(pfi_input*,const pfi_input_event*);
  plf_status (*snapshot)(pfi_input*,pfi_input_snapshot*);
} pfi_input_api_v1;
const pfi_input_api_v1* pfi_input_get_api(uint32_t major,uint32_t min_minor);
#ifdef __cplusplus
}
#endif
#endif
