#ifndef POSTLAIN_UI_FRAMEWORK_H
#define POSTLAIN_UI_FRAMEWORK_H

/* Declarative retained UI reconciliation atop the existing Composition engine.
 * Caller owns pxc_runtime and must serialize all its calls with this session.
 * UI never renders, schedules, owns GPU resources or duplicates focus policy.
 */
#include "experience/composition/abi/postlain_composition.h"

#ifdef __cplusplus
extern "C" {
#endif
enum { PFU_ABI_MAJOR=1, PFU_ABI_MINOR=0, PFU_MAX_COMPONENTS=256 };
typedef struct pfu_session pfu_session;
typedef struct pfu_element {
    uint32_t struct_size, kind, style_id, flags;
    uint64_t key, parent_key;
    float x,y,width,height;
    plf_string_view label; /* borrowed only during reconcile, max 95 bytes */
} pfu_element;
typedef struct pfu_snapshot {
    uint32_t struct_size, max_components, active_components, reserved;
    uint64_t revision, component_creations, component_updates, component_removals;
} pfu_snapshot;
typedef struct pfu_api_v1 {
    uint32_t struct_size, major, minor;
    plf_status (*create)(pxc_runtime* borrowed_engine,uint32_t max_components,pfu_session**);
    /* Checked destroy removes only nodes managed by this UI session. */
    plf_status (*destroy_checked)(pfu_session**);
    /* Full logical UI snapshot, not an additive patch. Recovery is idempotent
     * after an engine failure but not transactional across Composition calls. */
    plf_status (*reconcile)(pfu_session*,const pfu_element*,uint32_t count);
    plf_status (*node_for_key)(pfu_session*,uint64_t key,uint64_t* node);
    plf_status (*snapshot)(pfu_session*,pfu_snapshot*);
} pfu_api_v1;
const pfu_api_v1* pfu_get_api(uint32_t major,uint32_t minimum_minor);
#ifdef __cplusplus
}
#endif
#endif
