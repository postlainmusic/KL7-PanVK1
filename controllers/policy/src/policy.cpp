#include "controllers/policy/postlain_policy.h"

namespace {
bool bit(uint32_t v) { return v <= 1; }
}
extern "C" plf_status plc_policy_choose(const plc_policy_request* request,
                                         plc_policy_decision* decision) {
    if (!request || !decision || request->struct_size != sizeof(plc_policy_request) ||
        decision->struct_size != sizeof(plc_policy_decision) ||
        !bit(request->safety_allowed) || !bit(request->has_user_choice) ||
        !bit(request->user_enabled) || !bit(request->has_adaptive_choice) ||
        !bit(request->adaptive_enabled) || !bit(request->default_enabled)) return PLF_INVALID_ARGUMENT;
    decision->enabled = 0;
    decision->source = PLC_POLICY_SAFETY;
    if (!request->safety_allowed) return PLF_OK;
    if (request->has_user_choice) {
        decision->enabled = request->user_enabled;
        decision->source = PLC_POLICY_USER;
    } else if (request->has_adaptive_choice) {
        decision->enabled = request->adaptive_enabled;
        decision->source = PLC_POLICY_ADAPTIVE;
    } else {
        decision->enabled = request->default_enabled;
        decision->source = PLC_POLICY_DEFAULT;
    }
    return PLF_OK;
}
