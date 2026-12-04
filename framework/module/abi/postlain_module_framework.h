#ifndef POSTLAIN_MODULE_FRAMEWORK_H
#define POSTLAIN_MODULE_FRAMEWORK_H

/* Module Framework: application-scoped source manifest/registration front-end.
 * Controller remains the only dependency planner, lifecycle owner, and
 * capability/policy authority. This library does not load shared objects.
 */
#include "framework/application/abi/postlain_application.h"
#ifdef __cplusplus
extern "C" {
#endif
enum { PFM_ABI_MAJOR=1, PFM_ABI_MINOR=1,PFM_MAX_MODULES=128,
       PFM_MAX_DEPENDENCIES=16,PFM_MAX_NAME_BYTES=96 };
typedef struct pfm_registry pfm_registry;
typedef uint32_t pfm_kind;
enum { PFM_ESSENTIAL=1,PFM_OPTIONAL=2,PFM_PLATFORM=3,PFM_EXTENSION=4 };
typedef struct pfm_manifest {
    uint32_t struct_size,kind;
    plm_module_descriptor descriptor; /* copied metadata by Controller */
} pfm_manifest;
typedef struct pfm_module_profile {
    uint32_t struct_size,kind;
    plf_string_view name;
    plm_version version;
    uint32_t registered,requested_active;
} pfm_module_profile;
typedef struct pfm_snapshot {
    uint32_t struct_size, registered_modules, active_requests, reserved;
    uint64_t revision, rejected_registrations;
} pfm_snapshot;
typedef struct pfm_api_v1 {
    uint32_t struct_size,major,minor;
    plf_status (*create)(pfa_application* borrowed_app,pfm_registry**);
    /* Registry and module callback userdata must outlive Controller registration.
     * Destroy fails until all registered modules have been unregistered. */
    plf_status (*destroy_checked)(pfm_registry**);
    plf_status (*register_module)(pfm_registry*,const pfm_manifest*);
    plf_status (*activate)(pfm_registry*,plf_string_view name);
    plf_status (*suspend)(pfm_registry*,plf_string_view name);
    plf_status (*resume)(pfm_registry*,plf_string_view name);
    plf_status (*unregister_module)(pfm_registry*,plf_string_view name);
    plf_status (*snapshot)(pfm_registry*,pfm_snapshot*);
    /* ABI 1.1: read exact published version and kind, plan/activate through
     * authoritative Controller, not a second dependency planner. */
    plf_status (*profile)(pfm_registry*,plf_string_view,pfm_module_profile*);
    plf_status (*activate_essential)(pfm_registry*);
    plf_status (*stop)(pfm_registry*,plf_string_view,uint32_t timeout_ms);
} pfm_api_v1;
const pfm_api_v1* pfm_get_api(uint32_t major,uint32_t minimum_minor);
#ifdef __cplusplus
}
#endif
#endif
