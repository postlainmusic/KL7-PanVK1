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
enum { PFU_ABI_MAJOR=1, PFU_ABI_MINOR=1, PFU_MAX_COMPONENTS=256 };
typedef struct pfu_session pfu_session;
typedef struct pfu_element {
    uint32_t struct_size, kind, style_id, flags;
    uint64_t key, parent_key;
    float x,y,width,height;
    plf_string_view label; /* borrowed only during reconcile, max 95 bytes */
} pfu_element;
typedef struct pfu_layout_node {
    uint32_t struct_size, mode; /* 0=absolute,1=column,2=row,3=grid */
    pfu_element element; /* positions resolved by layout, parent_key links */
    float gap, inset; /* pixels */
    uint32_t columns, reserved;
} pfu_layout_node;
typedef struct pfu_layout_config {
    uint32_t struct_size, rtl;
    float width, height, scale, padding;
    uint32_t start_index, item_limit; /* optional visible slice for root list */
} pfu_layout_config;
typedef struct pfu_material {
    uint32_t struct_size, rgba, style_id, reserved;
    uint64_t key, texture_id;
    float opacity, corner_radius;
} pfu_material;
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
    /* ABI 1.1 append-only. All operations borrow the Composition runtime. */
    plf_status (*reconcile_layout)(pfu_session*,const pfu_layout_config*,
                                  const pfu_layout_node*,uint32_t count);
    plf_status (*material)(pfu_session*,const pfu_material*);
    plf_status (*style)(pfu_session*,const pxc_style*);
    plf_status (*visual)(pfu_session*,const pxc_visual_profile*);
    plf_status (*texture)(pfu_session*,const pxc_texture*);
    plf_status (*font)(pfu_session*,const pxc_bitmap_font*);
    plf_status (*accessibility)(pfu_session*,uint64_t key,pxc_accessibility*);
} pfu_api_v1;
const pfu_api_v1* pfu_get_api(uint32_t major,uint32_t minimum_minor);
#ifdef __cplusplus
}
#endif
#endif
