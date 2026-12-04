#include "platform/abi/postlain_platform.h"

#include <atomic>
#include <cstdint>
#include <new>
#include <utility>

/* Pure bridge, not a new scheduler: Controller retains all policy/lifecycle
 * authority and Foundation retains all work scheduling. No background thread,
 * implicit device probing or global singleton is created here.
 */
struct plp_host {
    std::atomic_flag gate = ATOMIC_FLAG_INIT;
    plp_adapter_v1 adapter{};
    const plc_api_v1* controller_api = nullptr;
    plc_controller* controller = nullptr;
    plc_capability_snapshot capabilities{};
    bool has_capabilities = false;
    uint64_t accepted_events = 0;
    uint64_t rejected_events = 0;
    uint64_t resource_observations = 0;
    uint64_t adapter_errors = 0;
    plp_resource_signal last_resource_signal{};
    bool has_resource_signal = false;
};

namespace {
template <typename F>
plf_status guarded(plp_host* h, F&& call) noexcept {
    if (!h) return PLF_INVALID_ARGUMENT;
    if (h->gate.test_and_set(std::memory_order_acquire)) return PLF_INVALID_STATE;
    plf_status status = PLF_INTERNAL_ERROR;
    try { status = std::forward<F>(call)(); }
    catch (const std::bad_alloc&) { status = PLF_OUT_OF_MEMORY; }
    catch (...) { status = PLF_INTERNAL_ERROR; }
    h->gate.clear(std::memory_order_release);
    return status;
}

/* Never compare C ABI structs with memcmp: padding is not part of the
 * identity. All semantically meaningful fields, including extended resource
 * signals, are immutable within an observation generation. */
bool same_signal(const plp_resource_signal& a, const plp_resource_signal& b) noexcept {
    return a.foreground == b.foreground &&
           a.latency_sensitive == b.latency_sensitive &&
           a.keep_background == b.keep_background &&
           a.generation == b.generation && a.now_tick == b.now_tick &&
           a.required_capabilities == b.required_capabilities &&
           a.cpu_pressure == b.cpu_pressure &&
           a.memory_pressure == b.memory_pressure &&
           a.thermal_pressure == b.thermal_pressure &&
           a.queue_pressure == b.queue_pressure &&
           a.gpu_pressure == b.gpu_pressure &&
           a.io_pressure == b.io_pressure &&
           a.energy_pressure == b.energy_pressure &&
           a.latency_pressure == b.latency_pressure &&
           a.max_workers == b.max_workers && a.max_pending == b.max_pending &&
           a.feedback_alpha == b.feedback_alpha &&
           a.enable_below == b.enable_below &&
           a.disable_above == b.disable_above &&
           a.cooldown_ticks == b.cooldown_ticks &&
           a.policy.struct_size == b.policy.struct_size &&
           a.policy.safety_allowed == b.policy.safety_allowed &&
           a.policy.has_user_choice == b.policy.has_user_choice &&
           a.policy.user_enabled == b.policy.user_enabled &&
           a.policy.has_adaptive_choice == b.policy.has_adaptive_choice &&
           a.policy.adaptive_enabled == b.policy.adaptive_enabled &&
           a.policy.default_enabled == b.policy.default_enabled;
}

bool valid_signal(const plp_resource_signal* s) noexcept {
    return s && s->struct_size == sizeof(*s) && s->reserved == 0 &&
           s->foreground <= 1 && s->latency_sensitive <= 1 &&
           s->keep_background <= 1 &&
           s->cpu_pressure <= 1000 && s->memory_pressure <= 1000 &&
           s->thermal_pressure <= 1000 && s->queue_pressure <= 1000 &&
           s->gpu_pressure <= 1000 && s->io_pressure <= 1000 &&
           s->energy_pressure <= 1000 && s->latency_pressure <= 1000 &&
           s->feedback_alpha <= 1000 && s->enable_below < s->disable_above &&
           s->disable_above <= 1000 &&
           s->max_workers >= 1 && s->max_workers <= PLF_MAX_WORKERS &&
           s->max_pending >= 1 && s->max_pending <= PLF_MAX_PENDING_TASKS &&
           s->policy.struct_size == sizeof(plc_policy_request);
}

plc_resource_budget_request base_budget(const plp_host* h, const plp_resource_signal* s) noexcept {
    plc_resource_budget_request b{};
    b.struct_size = sizeof(b);
    b.foreground = s->foreground;
    b.latency_sensitive = s->latency_sensitive;
    b.keep_background = s->keep_background;
    b.cpu_pressure = s->cpu_pressure;
    b.memory_pressure = s->memory_pressure;
    b.thermal_pressure = s->thermal_pressure;
    b.queue_pressure = s->queue_pressure;
    b.max_workers = s->max_workers;
    b.max_pending = s->max_pending;
    b.available_capabilities = h->has_capabilities ?
        (h->capabilities.known & h->capabilities.hardware &
         h->capabilities.os_supported & h->capabilities.permitted &
         h->capabilities.runtime_available) : 0;
    b.required_capabilities = s->required_capabilities;
    b.policy = s->policy;
    return b;
}

plf_status create(const plp_adapter_v1* adapter, plp_host** out) noexcept {
    if (!out) return PLF_INVALID_ARGUMENT;
    *out = nullptr;
    if (!adapter || adapter->struct_size != sizeof(*adapter) ||
        adapter->major != PLP_ADAPTER_MAJOR || adapter->minor > PLP_ADAPTER_MINOR ||
        adapter->platform < PLP_PLATFORM_ANDROID || adapter->platform > PLP_PLATFORM_WEB)
        return PLF_INVALID_ARGUMENT;
    const auto* api = plc_get_api(PLC_ABI_MAJOR, PLC_ABI_MINOR);
    if (!api || api->struct_size < sizeof(plc_api_v1)) return PLF_INVALID_STATE;
    try {
        auto* h = new plp_host();
        h->adapter = *adapter;
        h->controller_api = api;
        const auto status = api->create(0, &h->controller);
        if (status != PLF_OK) { delete h; return status; }
        *out = h;
        return PLF_OK;
    } catch (const std::bad_alloc&) { return PLF_OUT_OF_MEMORY; }
    catch (...) { return PLF_INTERNAL_ERROR; }
}

plf_status destroy_checked(plp_host** handle, uint32_t timeout_ms) noexcept {
    if (!handle || !*handle) return PLF_INVALID_ARGUMENT;
    auto* h = *handle;
    /* Destroy is externally serialized with handle lifetime. The gate avoids
     * reentrancy but cannot protect callers that race with a freed pointer. */
    if (h->gate.test_and_set(std::memory_order_acquire)) return PLF_INVALID_STATE;
    const auto status = h->controller_api->destroy_checked(&h->controller, timeout_ms);
    if (status != PLF_OK) {
        h->gate.clear(std::memory_order_release);
        return status; /* Keep both owners alive for a safe retry. */
    }
    delete h;
    *handle = nullptr;
    return PLF_OK;
}

plf_status ingest(plp_host* h, const plc_capability_snapshot* observed) noexcept {
    return guarded(h, [&]() -> plf_status {
        if (!observed || observed->struct_size != sizeof(*observed) ||
            observed->reserved) return PLF_INVALID_ARGUMENT;
        const auto status = h->controller_api->ingest_capabilities(h->controller, observed);
        /* Controller may publish a revoked mask even when module cleanup
         * fails. Read back its authoritative accepted generation instead of
         * inferring from a failed return code. */
        plc_capability_snapshot current{};
        current.struct_size = sizeof(current);
        if (h->controller_api->get_capability_snapshot(h->controller, &current) == PLF_OK) {
            h->capabilities = current;
            h->has_capabilities = true;
        }
        if (status == PLF_OK) ++h->accepted_events;
        else ++h->rejected_events;
        return status;
    });
}

plf_status refresh(plp_host* h) noexcept {
    return guarded(h, [&]() -> plf_status {
        if (!h->adapter.capabilities) return PLF_NOT_FOUND;
        plc_capability_snapshot observed{};
        observed.struct_size = sizeof(observed);
        plf_status result = PLF_INTERNAL_ERROR;
        try { result = h->adapter.capabilities(h->adapter.user, &observed); }
        catch (...) { result = PLF_INTERNAL_ERROR; }
        if (result != PLF_OK) {
            if (result != PLF_NOT_FOUND) ++h->adapter_errors;
            return result;
        }
        if (observed.struct_size != sizeof(observed) || observed.reserved) {
            ++h->adapter_errors;
            return PLF_INCOMPATIBLE_SCHEMA;
        }
        result = h->controller_api->ingest_capabilities(h->controller, &observed);
        plc_capability_snapshot current{};
        current.struct_size = sizeof(current);
        if (h->controller_api->get_capability_snapshot(h->controller, &current) == PLF_OK) {
            h->capabilities = current;
            h->has_capabilities = true;
        }
        if (result == PLF_OK) ++h->accepted_events;
        else ++h->rejected_events;
        return result;
    });
}

plf_status assess(plp_host* h, uint64_t required, plp_feature_result* out) noexcept {
    return guarded(h, [&]() -> plf_status {
        if (!out || out->struct_size != sizeof(*out)) return PLF_INVALID_ARGUMENT;
        plp_feature_result result{};
        result.struct_size = sizeof(result);
        if (!h->has_capabilities) {
            result.unknown = required;
            result.state = PLP_FEATURE_UNKNOWN;
        } else {
            plc_capability_assessment a{};
            a.struct_size = sizeof(a);
            const auto status = plc_capability_assess(&h->capabilities, required, &a);
            if (status != PLF_OK) return status;
            result.available = a.available;
            result.missing = a.missing;
            result.unknown = a.unknown;
            const auto restricted = required & h->capabilities.known &
                h->capabilities.hardware & h->capabilities.os_supported &
                h->capabilities.runtime_available & ~h->capabilities.permitted;
            result.state = a.unknown ? PLP_FEATURE_UNKNOWN :
                           restricted ? PLP_FEATURE_RESTRICTED :
                           a.missing ? PLP_FEATURE_UNAVAILABLE : PLP_FEATURE_AVAILABLE;
        }
        *out = result;
        return PLF_OK;
    });
}

plf_status device_info(plp_host* h, plp_device_info* out) noexcept {
    return guarded(h, [&]() -> plf_status {
        if (!out || out->struct_size != sizeof(*out)) return PLF_INVALID_ARGUMENT;
        if (!h->adapter.device_info) return PLF_NOT_FOUND;
        plp_device_info info{};
        info.struct_size = sizeof(info);
        plf_status status = PLF_INTERNAL_ERROR;
        try { status = h->adapter.device_info(h->adapter.user, &info); }
        catch (...) { status = PLF_INTERNAL_ERROR; }
        if (status != PLF_OK) {
            if (status != PLF_NOT_FOUND) ++h->adapter_errors;
            return status;
        }
        if (info.struct_size != sizeof(info) || info.platform != h->adapter.platform ||
            info.reserved[0] || info.reserved[1]) {
            ++h->adapter_errors;
            return PLF_INCOMPATIBLE_SCHEMA;
        }
        *out = info;
        return PLF_OK;
    });
}

plf_status reconcile(plp_host* h, const plp_resource_signal* s,
                     plc_controller_adaptation* out) noexcept {
    return guarded(h, [&]() -> plf_status {
        if (!valid_signal(s) || !out || out->struct_size != sizeof(*out))
            return PLF_INVALID_ARGUMENT;
        if (h->has_resource_signal) {
            const auto& prev = h->last_resource_signal;
            if (s->generation < prev.generation || s->now_tick < prev.now_tick ||
                (s->generation == prev.generation && !same_signal(*s, prev))) {
                ++h->rejected_events;
                return PLF_INVALID_STATE;
            }
        }
        plc_controller_observation o{};
        o.struct_size = sizeof(o);
        o.foreground = s->foreground;
        o.latency_sensitive = s->latency_sensitive;
        o.keep_background = s->keep_background;
        o.generation = s->generation;
        o.now_tick = s->now_tick;
        o.cpu_pressure = s->cpu_pressure;
        o.memory_pressure = s->memory_pressure;
        o.thermal_pressure = s->thermal_pressure;
        o.queue_pressure = s->queue_pressure;
        o.max_workers = s->max_workers;
        o.max_pending = s->max_pending;
        o.feedback_alpha = s->feedback_alpha;
        o.enable_below = s->enable_below;
        o.disable_above = s->disable_above;
        o.cooldown_ticks = s->cooldown_ticks;
        o.required_capabilities = s->required_capabilities;
        o.policy = s->policy;
        /* GPU/IO/energy/latency signals remain available via evaluate_extended.
         * Do not silently remap them into fabricated CPU/thermal readings. */
        const auto status = h->controller_api->reconcile(h->controller, &o, out);
        if (status == PLF_OK) {
            h->last_resource_signal = *s;
            h->has_resource_signal = true;
            ++h->resource_observations;
            ++h->accepted_events;
        } else ++h->rejected_events;
        return status;
    });
}

plf_status evaluate_extended(plp_host* h, const plp_resource_signal* s,
                             plc_resource_budget_decision* out) noexcept {
    return guarded(h, [&]() -> plf_status {
        if (!valid_signal(s) || !out || out->struct_size != sizeof(*out))
            return PLF_INVALID_ARGUMENT;
        plc_resource_extended_request req{};
        req.struct_size = sizeof(req);
        req.base = base_budget(h, s);
        req.gpu_pressure = s->gpu_pressure;
        req.io_pressure = s->io_pressure;
        req.energy_pressure = s->energy_pressure;
        req.latency_pressure = s->latency_pressure;
        return plc_resource_budget_evaluate_extended(&req, out);
    });
}

plf_status register_module(plp_host* h, const plm_module_descriptor* descriptor) noexcept {
    return guarded(h, [&]() { return h->controller_api->register_module(h->controller, descriptor); });
}
plf_status activate_one(plp_host* h, plf_string_view id) noexcept {
    return guarded(h, [&]() { return h->controller_api->activate_one(h->controller, id); });
}
plf_status stop_one_for(plp_host* h, plf_string_view id, uint32_t timeout_ms) noexcept {
    return guarded(h, [&]() { return h->controller_api->stop_one_for(h->controller, id, timeout_ms); });
}
plf_status unregister_module(plp_host* h, plf_string_view id) noexcept {
    return guarded(h, [&]() { return h->controller_api->unregister_module(h->controller, id); });
}
plf_status snapshot(plp_host* h, plp_runtime_snapshot* out) noexcept {
    return guarded(h, [&]() -> plf_status {
        if (!out || out->struct_size != sizeof(*out)) return PLF_INVALID_ARGUMENT;
        plp_runtime_snapshot next{};
        next.struct_size = sizeof(next);
        next.platform = h->adapter.platform;
        next.has_capability_observation = h->has_capabilities ? 1U : 0U;
        if (h->has_capabilities) {
            next.capability_generation = h->capabilities.generation;
            next.known_capabilities = h->capabilities.known;
            next.effective_capabilities = h->capabilities.known & h->capabilities.hardware &
                h->capabilities.os_supported & h->capabilities.permitted &
                h->capabilities.runtime_available;
        }
        next.accepted_events = h->accepted_events;
        next.rejected_events = h->rejected_events;
        next.resource_observations = h->resource_observations;
        next.adapter_errors = h->adapter_errors;
        next.controller.struct_size = sizeof(next.controller);
        const auto status = h->controller_api->snapshot(h->controller, &next.controller);
        if (status != PLF_OK) return status;
        *out = next;
        return PLF_OK;
    });
}

plf_status apply_budget(plp_host* h, const plc_resource_budget_decision* budget) noexcept {
    return guarded(h, [&]() -> plf_status {
        if (!budget || budget->struct_size != sizeof(*budget) ||
            budget->eligible > 1) return PLF_INVALID_ARGUMENT;
        plc_resource_budget_decision effective = *budget;
        if (!effective.eligible) {
            /* Denial cannot leave a stale high-concurrency budget active. */
            effective.eligible = PLC_RESOURCE_ELIGIBLE;
            effective.worker_limit = 1;
            effective.max_pending = 1;
            effective.priority = 0;
        }
        return h->controller_api->apply_budget(h->controller, &effective);
    });
}
plf_status suspend_one(plp_host* h, plf_string_view id) noexcept {
    return guarded(h, [&]() { return h->controller_api->suspend_one(h->controller, id); });
}
plf_status resume_one(plp_host* h, plf_string_view id) noexcept {
    return guarded(h, [&]() { return h->controller_api->resume_one(h->controller, id); });
}
plf_status recover_one(plp_host* h, plf_string_view id, const plc_recovery_request* r,
                       plc_recovery_decision* out) noexcept {
    return guarded(h, [&]() { return h->controller_api->recover_one(h->controller, id, r, out); });
}

plf_status dispatch(plp_host* h, const plp_event* event,
                    plc_controller_adaptation* adaptation) noexcept {
    if (!h || !event || event->struct_size != sizeof(*event) ||
        event->reserved || event->reserved2 || !event->payload)
        return PLF_INVALID_ARGUMENT;
    if (event->type == PLP_EVENT_CAPABILITIES) {
        if (event->payload_size != sizeof(plc_capability_snapshot) || adaptation)
            return PLF_INVALID_ARGUMENT;
        return ingest(h, static_cast<const plc_capability_snapshot*>(event->payload));
    }
    if (event->type == PLP_EVENT_RESOURCE_PRESSURE) {
        if (event->payload_size != sizeof(plp_resource_signal) || !adaptation)
            return PLF_INVALID_ARGUMENT;
        return reconcile(h, static_cast<const plp_resource_signal*>(event->payload), adaptation);
    }
    return PLF_INCOMPATIBLE_SCHEMA;
}

const plp_api_v1 API{sizeof(plp_api_v1), PLP_ABI_MAJOR, PLP_ABI_MINOR, create,
    destroy_checked, refresh, ingest, assess, device_info, reconcile,
    evaluate_extended, register_module, activate_one, stop_one_for,
    unregister_module, snapshot, apply_budget, suspend_one, resume_one, recover_one, dispatch};
} // namespace

extern "C" const plp_api_v1* plp_get_api(uint32_t major, uint32_t minimum_minor) {
    return major == PLP_ABI_MAJOR && minimum_minor <= PLP_ABI_MINOR ? &API : nullptr;
}
