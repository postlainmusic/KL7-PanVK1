#ifndef POSTLAIN_POLICY_CONTROLLER_H
#define POSTLAIN_POLICY_CONTROLLER_H

#include "foundation/abi/postlain_foundation.h"
#ifdef __cplusplus
extern "C" {
#endif

enum { PLC_POLICY_SAFETY = 1, PLC_POLICY_USER = 2,
       PLC_POLICY_ADAPTIVE = 3, PLC_POLICY_DEFAULT = 4 };
/* Boolean selection is deliberately narrow: allowed/enabled vs disabled.
 * Safety veto always wins. Otherwise explicit user > adaptive > default. */
typedef struct plc_policy_request {
    uint32_t struct_size;
    uint32_t safety_allowed;
    uint32_t has_user_choice;
    uint32_t user_enabled;
    uint32_t has_adaptive_choice;
    uint32_t adaptive_enabled;
    uint32_t default_enabled;
} plc_policy_request;

typedef struct plc_policy_decision {
    uint32_t struct_size;
    uint32_t enabled;
    uint32_t source;
} plc_policy_decision;

plf_status plc_policy_choose(const plc_policy_request* request,
                             plc_policy_decision* decision);
#ifdef __cplusplus
}
#endif
#endif
