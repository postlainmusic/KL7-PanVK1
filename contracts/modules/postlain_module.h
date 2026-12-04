#ifndef POSTLAIN_MODULE_CONTRACT_H
#define POSTLAIN_MODULE_CONTRACT_H

/* Versioned C99 descriptor consumed by the POSTLAIN Master Controller.
 * Strings/dependency arrays are copied at registration; callbacks and user data are borrowed.
 * Public operations are admitted nonblockingly by Master; callers retain responsibility for pointer lifetime during destruction. */
#include "foundation/abi/postlain_foundation.h"

#ifdef __cplusplus
extern "C" {
#endif

enum { PLM_CONTRACT_MAJOR = 1, PLM_CONTRACT_MINOR = 1 };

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
    /* Optional ABI 1.1 suffix; old descriptors ending at user stay accepted.
     * Suspend preserves initialized resources; resume re-enters ACTIVE without
     * calling initialize/start. Stop/shutdown remain valid when suspended. */
    plm_callback suspend;
    plm_callback resume;
} plm_module_descriptor;

typedef uint32_t plm_module_state;
enum {
    PLM_REGISTERED = 0,
    PLM_ACTIVE = 1,
    PLM_FAILED = 2,
    PLM_SUSPENDED = 3
};

#ifdef __cplusplus
}
#endif
#endif
