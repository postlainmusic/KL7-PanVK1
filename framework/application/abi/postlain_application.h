#ifndef POSTLAIN_APPLICATION_FRAMEWORK_H
#define POSTLAIN_APPLICATION_FRAMEWORK_H

/* POSTLAIN Application Framework 1.0; C99 ABI, native app context owner.
 * Each context owns a separate Platform host, whose Controller owns its
 * Foundation context. No extra worker, policy engine, OS control or singleton.
 * All methods are caller-serialized; concurrent calls fail INVALID_STATE.
 * Adapter callbacks/userdata are borrowed and must outlive the context.
 */
#include "platform/abi/postlain_platform.h"
#include "experience/composition/abi/postlain_composition.h"

#ifdef __cplusplus
extern "C" {
#endif

enum { PFA_ABI_MAJOR=1, PFA_ABI_MINOR=2 };

typedef struct pfa_application pfa_application;
typedef struct pfa_experience pfa_experience;
typedef struct pfa_experience_config {
    uint32_t struct_size, event_capacity, width, height;
    uint32_t max_nodes, max_motions, max_voices, sample_rate;
    uint64_t frame_budget_ns, memory_budget_bytes;
    uint32_t reserved[2];
} pfa_experience_config;
typedef struct pfa_experience_snapshot {
    uint32_t struct_size, reserved;
    ple_snapshot kernel;
    pxc_qualification composition;
} pfa_experience_snapshot;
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
    /* ABI 1.2: bounded owner-thread Experience bootstrap. An Experience
     * session retains its parent application until explicit checked destroy.
     * Platform host stays owned by Application, not by the Experience engine.
     */
    plf_status (*experience_create)(pfa_application*,const pfa_experience_config*,
                                    pfa_experience**);
    plf_status (*experience_destroy)(pfa_experience**);
    plf_status (*experience_attach)(pfa_experience*,const ple_surface*);
    plf_status (*experience_detach)(pfa_experience*);
    plf_status (*experience_activate)(pfa_experience*);
    plf_status (*experience_suspend)(pfa_experience*);
    plf_status (*experience_resume)(pfa_experience*);
    plf_status (*experience_snapshot)(pfa_experience*,pfa_experience_snapshot*);
    plf_status (*experience_render)(pfa_experience*,uint64_t now_ns,pxc_frame*);
    plf_status (*experience_present)(pfa_experience*,uint64_t now_ns);
    plf_status (*experience_borrow_composition)(pfa_experience*,pxc_runtime**);
} pfa_api_v1;

const pfa_api_v1* pfa_get_api(uint32_t requested_major,uint32_t minimum_minor);

#ifdef __cplusplus
}
#endif
#endif
