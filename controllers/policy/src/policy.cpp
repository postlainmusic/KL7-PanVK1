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

extern "C" plf_status plc_policy_adapt(const plc_adaptive_request* r,
                                       plc_adaptive_decision* d) {
    if (!r || !d || r->struct_size != sizeof(*r) || d->struct_size != sizeof(*d) ||
        !bit(r->safety_allowed) || !bit(r->has_user_choice) ||
        !bit(r->user_enabled) || !bit(r->current_enabled) ||
        r->pressure_per_mille > 1000 || r->disable_above > 1000 ||
        r->enable_below >= r->disable_above || r->now_tick < r->last_transition_tick)
        return PLF_INVALID_ARGUMENT;
    d->enabled = r->current_enabled;
    d->reason = PLC_ADAPTIVE_HOLD;
    d->source = PLC_POLICY_ADAPTIVE;
    d->transition_tick = r->last_transition_tick;
    if (!r->safety_allowed || r->has_user_choice) {
        d->enabled = r->safety_allowed ? r->user_enabled : 0;
        d->source = r->safety_allowed ? PLC_POLICY_USER : PLC_POLICY_SAFETY;
        d->reason = PLC_ADAPTIVE_OVERRIDE;
    } else {
        const uint32_t target = r->pressure_per_mille >= r->disable_above ? 0U :
                                r->pressure_per_mille <= r->enable_below ? 1U : r->current_enabled;
        if (target != r->current_enabled) {
            if (r->now_tick - r->last_transition_tick >= r->cooldown_ticks) {
                d->enabled = target;
                d->reason = PLC_ADAPTIVE_PRESSURE;
            } else {
                d->reason = PLC_ADAPTIVE_COOLDOWN;
            }
        }
    }
    d->changed = (d->enabled != r->current_enabled) ? 1U : 0U;
    if (d->changed) d->transition_tick = r->now_tick;
    return PLF_OK;
}

extern "C" plf_status plc_policy_feedback(const plc_feedback_request* r,
                                          plc_feedback_decision* d) {
    if (!r || !d || r->struct_size != sizeof(*r) || d->struct_size != sizeof(*d) ||
        r->previous > 1000 || r->sample > 1000 || r->alpha_per_mille > 1000)
        return PLF_INVALID_ARGUMENT;
    const uint32_t smooth = (r->previous * (1000 - r->alpha_per_mille) +
                             r->sample * r->alpha_per_mille + 500) / 1000;
    const int32_t delta = static_cast<int32_t>(smooth) - static_cast<int32_t>(r->previous);
    const int32_t estimate = static_cast<int32_t>(smooth) + delta;
    d->smoothed = smooth;
    d->trend = delta;
    d->predicted = estimate < 0 ? 0U : estimate > 1000 ? 1000U :
                    static_cast<uint32_t>(estimate);
    return PLF_OK;
}
