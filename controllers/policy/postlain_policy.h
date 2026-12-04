#ifndef POSTLAIN_POLICY_CONTROLLER_H
#define POSTLAIN_POLICY_CONTROLLER_H

#include "foundation/abi/postlain_foundation.h"
#ifdef __cplusplus
extern "C" {
#endif

enum { PLC_POLICY_SAFETY = 1, PLC_POLICY_USER = 2,
       PLC_POLICY_ADAPTIVE = 3, PLC_POLICY_DEFAULT = 4 };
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

/* Pure bounded adaptive step; caller maintains state and supplies monotonic ticks.
 * No background timers, threads, hidden writes or continuous monitoring.
 * enable_below must be strictly smaller than disable_above. Pressure 0..1000.
 * now_tick and last_transition_tick use the same monotonic clock units. */
typedef struct plc_adaptive_request {
    uint32_t struct_size;
    uint32_t safety_allowed;
    uint32_t has_user_choice;
    uint32_t user_enabled;
    uint32_t current_enabled;
    uint32_t pressure_per_mille;
    uint32_t enable_below;
    uint32_t disable_above;
    uint64_t now_tick;
    uint64_t last_transition_tick;
    uint64_t cooldown_ticks;
} plc_adaptive_request;
enum { PLC_ADAPTIVE_HOLD = 0, PLC_ADAPTIVE_PRESSURE = 1,
       PLC_ADAPTIVE_COOLDOWN = 2, PLC_ADAPTIVE_OVERRIDE = 3 };
typedef struct plc_adaptive_decision {
    uint32_t struct_size;
    uint32_t enabled;
    uint32_t changed;
    uint32_t source;
    uint32_t reason;
    uint64_t transition_tick;
} plc_adaptive_decision;
plf_status plc_policy_adapt(const plc_adaptive_request* request,
                            plc_adaptive_decision* decision);
/* Deterministic EWMA and one-step trend estimate; called only for new observations.
 * Does not sample devices or retain hidden state. 0..1000 fixed-point units. */
typedef struct plc_feedback_request {
    uint32_t struct_size;
    uint32_t previous;
    uint32_t sample;
    uint32_t alpha_per_mille;
} plc_feedback_request;
typedef struct plc_feedback_decision {
    uint32_t struct_size;
    uint32_t smoothed;
    uint32_t predicted;
    int32_t trend;
} plc_feedback_decision;
plf_status plc_policy_feedback(const plc_feedback_request* request,
                               plc_feedback_decision* decision);
#ifdef __cplusplus
}
#endif
#endif
