#ifndef POSTLAIN_APPLICATION_FRAMEWORK_H
#define POSTLAIN_APPLICATION_FRAMEWORK_H

/* POSTLAIN Application Framework 1.0; C99 ABI, native app context owner.
 * Each context owns a separate Platform host, whose Controller owns its
 * Foundation context. No extra worker, policy engine, OS control or singleton.
 * All methods are caller-serialized; concurrent calls fail INVALID_STATE.
 * Adapter callbacks/userdata are borrowed and must outlive the context.
 */
#include "platform/abi/postlain_platform.h"

#ifdef __cplusplus
extern "C" {
#endif

enum { PFA_ABI_MAJOR=1, PFA_ABI_MINOR=1 };

typedef struct pfa_application pfa_application;
typedef uint32_t pfa_state;
enum {
    PFA_COLD=0, PFA_PREPARED=1, PFA_ACTIVE=2,
    PFA_STANDBY=3, PFA_SUSPENDED=4
};

typedef struct pfa_snapshot {
    uint32_t struct_size;
    uint32_t state;
    uint32_t has_host;
    uint32_t reserved;
    uint64_t lifecycle_revision;
    plp_runtime_snapshot platform; /* actual delegated Controller counters */
} pfa_snapshot;

/* Explicit transitions; READY does not automatically enable modules.
 * Module operations delegate to Platform/Controller. A suspended application
 * does not implicitly freeze external apps or stop background user audio.
 */
typedef struct pfa_api_v1 {
    uint32_t struct_size, major, minor;
    plf_status (*create)(const plp_adapter_v1*, pfa_application**);
    plf_status (*prepare)(pfa_application*);
    plf_status (*enter_foreground)(pfa_application*);
    plf_status (*enter_standby)(pfa_application*);
    plf_status (*suspend)(pfa_application*);
    plf_status (*resume)(pfa_application*);
    plf_status (*module_register)(pfa_application*,const plm_module_descriptor*);
    plf_status (*module_activate)(pfa_application*,plf_string_view);
    plf_status (*module_suspend)(pfa_application*,plf_string_view);
    plf_status (*module_resume)(pfa_application*,plf_string_view);
    plf_status (*module_stop)(pfa_application*,plf_string_view,uint32_t timeout_ms);
    plf_status (*module_unregister)(pfa_application*,plf_string_view);
    plf_status (*refresh_capabilities)(pfa_application*);
    plf_status (*reconcile)(pfa_application*,const plp_resource_signal*,
                             plc_controller_adaptation*);
    plf_status (*snapshot)(pfa_application*,pfa_snapshot*);
    /* Successful shutdown releases the owned Platform host and returns COLD.
     * Failed shutdown retains all ownership for explicit retry. */
    plf_status (*shutdown)(pfa_application*,uint32_t timeout_ms);
    plf_status (*destroy_checked)(pfa_application**,uint32_t timeout_ms);
    /* ABI 1.1 append-only: direct observed capability and Controller budgets. */
    plf_status (*device_info)(pfa_application*,plp_device_info*);
    plf_status (*assess)(pfa_application*,uint64_t required,plp_feature_result*);
    plf_status (*evaluate_extended)(pfa_application*,const plp_resource_signal*,
                                     plc_resource_budget_decision*);
    plf_status (*apply_budget)(pfa_application*,const plc_resource_budget_decision*);
    plf_status (*module_recover)(pfa_application*,plf_string_view,
                                 const plc_recovery_request*,plc_recovery_decision*);
} pfa_api_v1;

const pfa_api_v1* pfa_get_api(uint32_t requested_major,uint32_t minimum_minor);

#ifdef __cplusplus
}
#endif
#endif
