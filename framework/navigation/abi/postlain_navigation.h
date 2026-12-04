#ifndef POSTLAIN_NAVIGATION_FRAMEWORK_H
#define POSTLAIN_NAVIGATION_FRAMEWORK_H
/* Fixed-capacity route graph, history and focus restoration. Not a renderer:
 * Composition owns spatial focus and the host supplies user transitions.
 */
#include "foundation/abi/postlain_foundation.h"
#include "experience/composition/abi/postlain_composition.h"
#ifdef __cplusplus
extern "C" {
#endif
enum { PFN_ABI_MAJOR=1, PFN_ABI_MINOR=1, PFN_MAX_ROUTES=128,
       PFN_MAX_HISTORY=256, PFN_MAX_LINK_BYTES=95 };
typedef struct pfn_navigation pfn_navigation;
typedef struct pfn_route {
    uint32_t struct_size, reserved;
    uint64_t id, parent;
    plf_string_view link; /* canonical internal route key, copied */
} pfn_route;
typedef struct pfn_viewport {
    uint32_t struct_size,reserved;
    float viewport_width,content_width,margin;
    float current_offset,focus_begin,focus_end;
    float new_offset; /* output when scroll_focus succeeds */
} pfn_viewport;
typedef struct pfn_snapshot {
    uint32_t struct_size, registered_routes, history_count, reserved;
    uint64_t current_route, focus_node, revision;
} pfn_snapshot;
typedef struct pfn_api_v1 {
    uint32_t struct_size, major, minor;
    plf_status (*create)(uint32_t max_routes,uint32_t max_history,pfn_navigation**);
    plf_status (*destroy_checked)(pfn_navigation**);
    plf_status (*define)(pfn_navigation*,const pfn_route*);
    plf_status (*enter_root)(pfn_navigation*,uint64_t route_id);
    plf_status (*push)(pfn_navigation*,uint64_t route_id);
    plf_status (*replace)(pfn_navigation*,uint64_t route_id);
    plf_status (*back)(pfn_navigation*);
    plf_status (*open_link)(pfn_navigation*,plf_string_view link);
    plf_status (*focus_set)(pfn_navigation*,uint64_t focus_node);
    plf_status (*snapshot)(pfn_navigation*,pfn_snapshot*);
    plf_status (*reset_to_root)(pfn_navigation*);
    /* ABI 1.1 append-only. Export/import user-owned navigation intent, not
     * encrypted or durable. All routes must be registered before restore. */
    plf_status (*export_checkpoint)(pfn_navigation*,uint8_t*,size_t,size_t*);
    plf_status (*import_checkpoint)(pfn_navigation*,const uint8_t*,size_t);
    plf_status (*scroll_focus)(pfn_navigation*,pfn_viewport*);
    plf_status (*focus_move)(pfn_navigation*,pxc_runtime*,uint32_t direction,
                             uint64_t* focused_node);
    plf_status (*transition)(pfn_navigation*,pxc_runtime*,uint64_t target_route,
                              pxc_motion* optional_motion);
} pfn_api_v1;
const pfn_api_v1* pfn_get_api(uint32_t major,uint32_t minimum_minor);
#ifdef __cplusplus
}
#endif
#endif
