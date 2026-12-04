#include "controllers/lifecycle/postlain_recovery.h"
extern "C" plf_status plc_lifecycle_recovery(const plc_recovery_request* r,
                                             plc_recovery_decision* d) {
    if (!r || !d || r->struct_size != sizeof(*r) || d->struct_size != sizeof(*d) ||
        r->reserved != 0 || r->safety_allowed > 1 || r->dependencies_ready > 1 ||
        r->max_attempts == 0 || r->max_attempts > 32 ||
        r->base_backoff_ticks > r->max_backoff_ticks ||
        r->now_tick < r->last_failure_tick) return PLF_INVALID_ARGUMENT;
    d->action = PLC_RECOVERY_STOP;
    d->wait_ticks = 0;
    d->reason = PLC_RECOVERY_REASON_READY;
    d->remaining_attempts = r->attempt < r->max_attempts ?
                            r->max_attempts - r->attempt : 0;
    if (!r->safety_allowed) {
        d->reason = PLC_RECOVERY_REASON_SAFETY;
    } else if (!d->remaining_attempts) {
        d->reason = PLC_RECOVERY_REASON_CIRCUIT_OPEN;
    } else if (!r->dependencies_ready) {
        d->action = PLC_RECOVERY_DEFER;
        d->reason = PLC_RECOVERY_REASON_DEPENDENCY;
    } else {
        uint64_t delay = r->base_backoff_ticks;
        for (uint32_t i = 1; i < r->attempt && delay < r->max_backoff_ticks; ++i) {
            delay = delay > r->max_backoff_ticks / 2 ? r->max_backoff_ticks : delay * 2;
        }
        const uint64_t elapsed = r->now_tick - r->last_failure_tick;
        if (elapsed < delay) {
            d->action = PLC_RECOVERY_DEFER;
            d->reason = PLC_RECOVERY_REASON_BACKOFF;
            d->wait_ticks = delay - elapsed;
        } else {
            d->action = PLC_RECOVERY_RETRY;
        }
    }
    return PLF_OK;
}
