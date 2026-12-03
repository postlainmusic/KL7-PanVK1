#ifndef POSTLAIN_MODULE_CONTRACT_H
#define POSTLAIN_MODULE_CONTRACT_H

/* Versioned C99 descriptor consumed by the POSTLAIN Master Controller.
 * Strings/dependency arrays are copied at registration; callbacks and user data are borrowed.
 * All operations are serialized by the caller, including destruction. */
#include "foundation/abi/postlain_foundation.h"

#ifdef __cplusplus
extern "C" {
#endif

enum { PLM_CONTRACT_MAJOR = 1, PLM_CONTRACT_MINOR = 0 };

typedef struct plm_version {
    uint32_t major;
    uint32_t minor;
} plm_version;

typedef struct plm_dependency {
    plf_string_view module_id;
    plm_version minimum; /* exact major, minimum minor */
    uint32_t optional; /* 0 required; nonzero optional */
} plm_dependency;

typedef plf_status (*plm_callback)(void* user, plf_context* foundation);

typedef struct plm_module_descriptor {
    uint32_t struct_size;
    uint32_t contract_major;
    uint32_t contract_minor;
    plf_string_view module_id;
    plm_version module_version;
    uint64_t required_capabilities; /* must be subset of controller's capabilities */
    const plm_dependency* dependencies;
    size_t dependency_count;
    plm_callback initialize;
    plm_callback start;
    plm_callback stop;
    plm_callback shutdown;
    void* user;
} plm_module_descriptor;

typedef uint32_t plm_module_state;
enum {
    PLM_REGISTERED = 0,
    PLM_ACTIVE = 1,
    PLM_FAILED = 2
};

#ifdef __cplusplus
}
#endif
#endif
