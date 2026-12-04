#ifndef POSTLAIN_ACTIVITY_FRAMEWORK_H
#define POSTLAIN_ACTIVITY_FRAMEWORK_H

/* Owned activity stack is an app/session navigation concern, never an OS
 * process manager. This library owns bounded restore snapshots and delegates
 * Controller-authorized module lifecycle through Application Framework.
 */
#include "framework/application/abi/postlain_application.h"
#ifdef __cplusplus
extern "C" {
#endif
enum { PFT_ABI_MAJOR=1,PFT_ABI_MINOR=0,PFT_MAX_ACTIVITIES=64,
       PFT_MAX_STACK=128,PFT_MAX_NAME_BYTES=64 };
typedef struct pft_session pft_session;
typedef uint32_t pft_activity_state;
enum { PFT_REGISTERED=1,PFT_ACTIVE=2,PFT_STANDBY=3,PFT_PAUSED=4 };
typedef struct pft_activity {
    uint32_t struct_size, reserved;
    uint64_t id;
    plf_string_view name; /* borrowed for call, copied */
    plf_string_view module_id; /* optional Controller module, copied */
    uint32_t keep_background, reserved2;
} pft_activity;
typedef struct pft_snapshot {
    uint32_t struct_size, activity_count, stack_depth, current_state;
    uint64_t current_id, revision, saved_revision;
} pft_snapshot;
typedef struct pft_api_v1 {
    uint32_t struct_size,major,minor;
    plf_status (*create)(pfa_application* borrowed_app,pft_session**);
    plf_status (*destroy_checked)(pft_session**);
    plf_status (*register_activity)(pft_session*,const pft_activity*);
    plf_status (*enter)(pft_session*,uint64_t activity_id);
    plf_status (*back)(pft_session*);
    plf_status (*pause)(pft_session*);
    plf_status (*resume)(pft_session*);
    plf_status (*snapshot)(pft_session*,pft_snapshot*);
    /* Snapshot restores intent within same live session only. Not disk. */
    plf_status (*checkpoint)(pft_session*);
    plf_status (*restore)(pft_session*);
} pft_api_v1;
const pft_api_v1* pft_get_api(uint32_t major,uint32_t minimum_minor);
#ifdef __cplusplus
}
#endif
#endif
