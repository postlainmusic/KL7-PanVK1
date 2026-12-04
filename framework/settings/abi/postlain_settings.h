#ifndef POSTLAIN_SETTINGS_FRAMEWORK_H
#define POSTLAIN_SETTINGS_FRAMEWORK_H
/* Layered application settings over the owner-owned Information Framework.
 * Local memory only. Controller remains the policy authority; supplied
 * effective capabilities must originate from a trusted Platform assessment.
 */
#include "framework/information/abi/postlain_information.h"
#include "framework/application/abi/postlain_application.h"
#ifdef __cplusplus
extern "C" {
#endif
enum { PFS_ABI_MAJOR=1, PFS_ABI_MINOR=2, PFS_MAX_DEFINITIONS=64,
       PFS_MAX_NAME_BYTES=48, PFS_MAX_PROFILE_BYTES=32 };
typedef struct pfs_settings pfs_settings;
typedef uint32_t pfs_scope;
enum { PFS_GLOBAL=1, PFS_DEVICE=2, PFS_APPLICATION=3, PFS_ACTIVITY=4,
       PFS_DEFAULT=5 };
typedef struct pfs_definition {
    uint32_t struct_size, reserved;
    plf_string_view name;
    pfi_value default_value, minimum, maximum;
    uint64_t required_capabilities; /* never grant; requires caller proof */
} pfs_definition;
typedef struct pfs_dependency {
    uint32_t struct_size, reserved;
    plf_string_view setting, requires_setting;
    pfi_value required_value;
} pfs_dependency;
typedef struct pfs_profile {
    uint32_t struct_size, reserved;
    plf_string_view device, application, activity; /* optional empty */
    uint64_t effective_capabilities; /* observed and permission-authorized */
} pfs_profile;
typedef struct pfs_resolution {
    uint32_t struct_size, scope;
    uint64_t revision;
    pfi_value value;
} pfs_resolution;
typedef struct pfs_api_v1 {
    uint32_t struct_size, major, minor;
    plf_status (*create)(pfs_settings**);
    plf_status (*destroy_checked)(pfs_settings**);
    plf_status (*define)(pfs_settings*,const pfs_definition*);
    plf_status (*set)(pfs_settings*,pfs_scope,plf_string_view profile,
                      plf_string_view name,const pfi_value*,uint64_t expected_revision);
    plf_status (*erase)(pfs_settings*,pfs_scope,plf_string_view profile,
                        plf_string_view name,uint64_t expected_revision);
    plf_status (*resolve)(pfs_settings*,const pfs_profile*,plf_string_view name,
                          pfs_resolution*);
    plf_status (*snapshot)(pfs_settings*,pfi_snapshot*);
    /* ABI 1.1: Platform-verified capability before protected mutation.
     * Exact revision makes undo fail safely after conflicting edits. */
    plf_status (*set_authorized)(pfs_settings*,pfa_application*,pfs_scope,
                                 plf_string_view profile,plf_string_view name,
                                 const pfi_value*,uint64_t expected_revision,
                                 uint64_t* undo_token);
    plf_status (*undo)(pfs_settings*,pfa_application*,uint64_t undo_token);
    plf_status (*preview)(pfs_settings*,const pfs_profile*,plf_string_view,
                           const pfi_value*,pfs_resolution*);
    /* ABI 1.2: declare acyclic typed setting dependencies; resolve with
     * explicit caller profile and authoritative capability mask. */
    plf_status (*dependency_register)(pfs_settings*,const pfs_dependency*);
    plf_status (*resolve_checked)(pfs_settings*,const pfs_profile*,plf_string_view,
                                  pfs_resolution*);
} pfs_api_v1;
const pfs_api_v1* pfs_get_api(uint32_t major,uint32_t minimum_minor);
#ifdef __cplusplus
}
#endif
#endif
