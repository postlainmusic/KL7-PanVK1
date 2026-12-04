#include "controllers/resource/postlain_resource.h"

extern "C" plf_status plc_resource_plan(const plc_resource_request* request,
                                         plc_resource_decision* decision) {
    if (!request || !decision || request->struct_size != sizeof(plc_resource_request) ||
        decision->struct_size != sizeof(plc_resource_decision) ||
        request->foreground > 1 || request->keep_background > 1) return PLF_INVALID_ARGUMENT;
    plc_capability_result capability{};
    capability.struct_size = sizeof(capability);
    auto status = plc_capability_evaluate(request->available_capabilities,
                                          request->required_capabilities, &capability);
    if (status != PLF_OK) return status;
    plc_policy_decision policy{};
    policy.struct_size = sizeof(policy);
    status = plc_policy_choose(&request->policy, &policy);
    if (status != PLF_OK) return status;
    decision->eligible = (capability.supported && policy.enabled) ? PLC_RESOURCE_ELIGIBLE : PLC_RESOURCE_INELIGIBLE;
    decision->priority = decision->eligible ? (request->foreground ? PLC_RESOURCE_FOREGROUND : PLC_RESOURCE_BACKGROUND) : 0;
    decision->policy_source = policy.source;
    decision->missing_capabilities = capability.missing;
    decision->keep_background = request->keep_background;
    return PLF_OK;
}

extern "C" plf_status plc_resource_budget_evaluate(const plc_resource_budget_request* r,
                                                    plc_resource_budget_decision* d) {
    if (!r || !d || r->struct_size != sizeof(*r) || d->struct_size != sizeof(*d) ||
        r->foreground > 1 || r->latency_sensitive > 1 || r->keep_background > 1 ||
        r->cpu_pressure > 1000 || r->memory_pressure > 1000 ||
        r->thermal_pressure > 1000 || r->queue_pressure > 1000 ||
        r->max_workers == 0 || r->max_workers > PLF_MAX_WORKERS ||
        r->max_pending == 0 || r->max_pending > PLF_MAX_CONFIGURED_PENDING_TASKS)
        return PLF_INVALID_ARGUMENT;
    plc_capability_result capability{sizeof(plc_capability_result), 0, 0, 0, 0};
    const auto status = plc_capability_evaluate(r->available_capabilities,
                                                  r->required_capabilities, &capability);
    if (status != PLF_OK) return status;
    plc_policy_decision policy{sizeof(plc_policy_decision), 0, 0};
    const auto pstatus = plc_policy_choose(&r->policy, &policy);
    if (pstatus != PLF_OK) return pstatus;
    d->eligible = (capability.supported && policy.enabled) ? PLC_RESOURCE_ELIGIBLE : PLC_RESOURCE_INELIGIBLE;
    d->missing_capabilities = capability.missing;
    d->keep_background = r->keep_background;
    d->policy_source = policy.source;
    d->reason_flags = (capability.supported ? 0U : static_cast<uint32_t>(PLC_RESOURCE_REASON_CAPABILITY)) |
                      (policy.enabled ? 0U : static_cast<uint32_t>(PLC_RESOURCE_REASON_POLICY));
    d->worker_limit = 1;
    d->max_pending = r->max_pending;
    d->priority = 0;
    if (!d->eligible) { d->max_pending = 1; return PLF_OK; }
    const uint32_t pressure = r->cpu_pressure > r->memory_pressure ?
                              r->cpu_pressure : r->memory_pressure;
    if (pressure >= 850 || r->queue_pressure >= 950) {
        d->reason_flags |= PLC_RESOURCE_REASON_PRESSURE;
        d->max_pending = r->max_pending > 4 ? r->max_pending / 2 : r->max_pending;
    }
    if (r->thermal_pressure >= 800) {
        d->reason_flags |= PLC_RESOURCE_REASON_THERMAL;
        d->worker_limit = 1;
    } else if (pressure >= 850) {
        d->worker_limit = 1;
    } else {
        /* Burst size is derived from pending pressure, not a permanent pool. */
        const uint32_t requested = r->queue_pressure >= 700 ? r->max_workers :
                                   r->queue_pressure >= 300 ? (r->max_workers + 1) / 2 : 1;
        d->worker_limit = requested > 0 ? requested : 1;
    }
    d->priority = r->latency_sensitive ? 3U : r->foreground ? 2U : 1U;
    return PLF_OK;
}

extern "C" plf_status plc_resource_budget_evaluate_extended(
    const plc_resource_extended_request* r, plc_resource_budget_decision* d) {
    if (!r || r->struct_size != sizeof(*r) ||
        r->gpu_pressure > 1000 || r->io_pressure > 1000 ||
        r->energy_pressure > 1000 || r->latency_pressure > 1000)
        return PLF_INVALID_ARGUMENT;
    const auto status = plc_resource_budget_evaluate(&r->base, d);
    if (status != PLF_OK || !d->eligible) return status;

    /* These limits apply exclusively to the Controller-owned Foundation queue.
     * Never infer GPU residency, disk throttling or battery permissions. */
    if (r->gpu_pressure >= 850) {
        d->reason_flags |= PLC_RESOURCE_REASON_GPU;
        if (d->worker_limit > 2) d->worker_limit = 2;
        const uint32_t cap = r->base.max_pending > 4 ? r->base.max_pending / 4 : 1U;
        if (d->max_pending > cap) d->max_pending = cap;
    }
    if (r->io_pressure >= 850) {
        d->reason_flags |= PLC_RESOURCE_REASON_IO;
        const uint32_t cap = r->base.max_pending > 4 ? r->base.max_pending / 4 : 1U;
        if (d->max_pending > cap) d->max_pending = cap;
    }
    if (r->energy_pressure >= 750) {
        d->reason_flags |= PLC_RESOURCE_REASON_ENERGY;
        d->worker_limit = 1;
        if (d->max_pending > 4) d->max_pending = 4;
    }
    if (r->latency_pressure >= 800) {
        d->reason_flags |= PLC_RESOURCE_REASON_LATENCY;
        if (r->energy_pressure < 750) d->priority = 3;
    }
    return PLF_OK;
}
