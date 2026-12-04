#ifndef POSTLAIN_SENSORY_FRAMEWORK_H
#define POSTLAIN_SENSORY_FRAMEWORK_H
/* Event-driven composition sonic/haptic delivery, no independent mixer.
 * All cue scheduling uses the existing Experience monotonic time domain.
 */
#include "experience/composition/abi/postlain_composition.h"
#ifdef __cplusplus
extern "C" {
#endif
enum { PFSN_ABI_MAJOR=1,PFSN_ABI_MINOR=1 };
typedef struct pfsn_session pfsn_session;
typedef struct pfsn_focus {
  uint32_t struct_size, foreground, audio_focused, muted;
  uint32_t reduce_motion, allow_haptics, reserved[2];
} pfsn_focus;
typedef struct pfsn_api_v1 {
  uint32_t struct_size,major,minor;
  plf_status (*create)(pxc_runtime* borrowed,pfsn_session**);
  plf_status (*destroy_checked)(pfsn_session**);
  plf_status (*preferences)(pfsn_session*,const pxc_preferences*);
  plf_status (*play)(pfsn_session*,pxc_sonic_cue*);
  plf_status (*haptic)(pfsn_session*,const pxc_haptic_cue*);
  plf_status (*flush_haptics)(pfsn_session*,uint64_t now_ns,
                              pxc_haptic_output,void*);
  plf_status (*mix)(pfsn_session*,int16_t*,uint32_t,uint64_t);
  plf_status (*submit)(pfsn_session*,uint32_t,uint64_t);
  plf_status (*focus_update)(pfsn_session*,const pfsn_focus*);
  plf_status (*feedback)(pfsn_session*,uint32_t event_kind,
                          pxc_sonic_cue* optional_sound,
                          const pxc_haptic_cue* optional_haptic);
} pfsn_api_v1;
const pfsn_api_v1* pfsn_get_api(uint32_t major,uint32_t minimum_minor);
#ifdef __cplusplus
}
#endif
#endif
