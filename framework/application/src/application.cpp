#include "framework/application/abi/postlain_application.h"
#include <atomic>
#include <new>
#include <utility>

struct pfa_application {
    std::atomic_flag gate = ATOMIC_FLAG_INIT;
    const plp_api_v1* api = nullptr;
    plp_adapter_v1 adapter{};
    plp_host* host = nullptr;
    pfa_state state = PFA_COLD;
    uint64_t revision = 0;
};

namespace {
template <typename F>
plf_status admitted(pfa_application* a,F&& f) noexcept {
    if (!a) return PLF_INVALID_ARGUMENT;
    if (a->gate.test_and_set(std::memory_order_acquire)) return PLF_INVALID_STATE;
    plf_status result = PLF_INTERNAL_ERROR;
    try { result = std::forward<F>(f)(); }
    catch (const std::bad_alloc&) { result = PLF_OUT_OF_MEMORY; }
    catch (...) { result = PLF_INTERNAL_ERROR; }
    a->gate.clear(std::memory_order_release);
    return result;
}
bool ready(const pfa_application* a) noexcept {
    return a->host && a->state != PFA_COLD;
}
plf_status create_app(const plp_adapter_v1* adapter,pfa_application** out) noexcept {
    if (!out) return PLF_INVALID_ARGUMENT;
    *out = nullptr;
    if (!adapter || adapter->struct_size != sizeof(*adapter) ||
        adapter->major != PLP_ADAPTER_MAJOR ||
        adapter->minor > PLP_ADAPTER_MINOR ||
        adapter->platform < PLP_PLATFORM_ANDROID ||
        adapter->platform > PLP_PLATFORM_LINUX)
        return PLF_INVALID_ARGUMENT;
    const auto* p = plp_get_api(PLP_ABI_MAJOR,PLP_ABI_MINOR);
    if (!p || p->struct_size < sizeof(plp_api_v1)) return PLF_INVALID_STATE;
    try {
        auto* a = new pfa_application();
        a->api = p;
        a->adapter = *adapter;
        *out = a;
        return PLF_OK;
    } catch (const std::bad_alloc&) { return PLF_OUT_OF_MEMORY; }
    catch (...) { return PLF_INTERNAL_ERROR; }
}
plf_status prepare(pfa_application* a) noexcept {
    return admitted(a,[&]() -> plf_status {
        if (a->state != PFA_COLD || a->host) return PLF_INVALID_STATE;
        plp_host* host = nullptr;
        const auto s = a->api->create(&a->adapter,&host);
        if (s != PLF_OK) return s;
        a->host = host;
        a->state = PFA_PREPARED;
        ++a->revision;
        return PLF_OK;
    });
}
plf_status enter_foreground(pfa_application* a) noexcept {
    return admitted(a,[&]() -> plf_status {
        if (!ready(a) || (a->state != PFA_PREPARED && a->state != PFA_STANDBY))
            return PLF_INVALID_STATE;
        a->state=PFA_ACTIVE;
        ++a->revision;
        return PLF_OK;
    });
}
plf_status standby(pfa_application* a) noexcept {
    return admitted(a,[&]() -> plf_status {
        if (!ready(a) || a->state != PFA_ACTIVE) return PLF_INVALID_STATE;
        a->state=PFA_STANDBY;
        ++a->revision;
        return PLF_OK;
    });
}
plf_status suspend_app(pfa_application* a) noexcept {
    return admitted(a,[&]() -> plf_status {
        if (!ready(a) || (a->state != PFA_ACTIVE && a->state != PFA_STANDBY))
            return PLF_INVALID_STATE;
        a->state=PFA_SUSPENDED;
        ++a->revision;
        return PLF_OK;
    });
}
plf_status resume_app(pfa_application* a) noexcept {
    return admitted(a,[&]() -> plf_status {
        if (!ready(a) || a->state != PFA_SUSPENDED) return PLF_INVALID_STATE;
        a->state=PFA_STANDBY; /* explicit host event promotes to foreground */
        ++a->revision;
        return PLF_OK;
    });
}
plf_status module_register(pfa_application* a,const plm_module_descriptor* desc) noexcept {
    return admitted(a,[&]() -> plf_status {
        if (!ready(a) || a->state != PFA_PREPARED) return PLF_INVALID_STATE;
        return a->api->register_module(a->host,desc);
    });
}
plf_status module_activate(pfa_application* a,plf_string_view id) noexcept {
    return admitted(a,[&]() -> plf_status {
        if (!ready(a) || a->state == PFA_SUSPENDED) return PLF_INVALID_STATE;
        return a->api->activate_one(a->host,id);
    });
}
plf_status module_suspend(pfa_application* a,plf_string_view id) noexcept {
    return admitted(a,[&]() -> plf_status {
        if (!ready(a)) return PLF_INVALID_STATE;
        return a->api->suspend_one(a->host,id);
    });
}
plf_status module_resume(pfa_application* a,plf_string_view id) noexcept {
    return admitted(a,[&]() -> plf_status {
        if (!ready(a)) return PLF_INVALID_STATE;
        return a->api->resume_one(a->host,id);
    });
}
plf_status module_stop(pfa_application* a,plf_string_view id,uint32_t ms) noexcept {
    return admitted(a,[&]() -> plf_status {
        if (!ready(a)) return PLF_INVALID_STATE;
        return a->api->stop_one_for(a->host,id,ms);
    });
}
plf_status module_unregister(pfa_application* a,plf_string_view id) noexcept {
    return admitted(a,[&]() -> plf_status {
        if (!ready(a)) return PLF_INVALID_STATE;
        return a->api->unregister_module(a->host,id);
    });
}
plf_status refresh(pfa_application* a) noexcept {
    return admitted(a,[&]() -> plf_status {
        return ready(a) ? a->api->refresh_capabilities(a->host) : PLF_INVALID_STATE;
    });
}
plf_status reconcile(pfa_application* a,const plp_resource_signal* signal,
                     plc_controller_adaptation* decision) noexcept {
    return admitted(a,[&]() -> plf_status {
        return ready(a) ? a->api->reconcile(a->host,signal,decision) : PLF_INVALID_STATE;
    });
}
plf_status snapshot(pfa_application* a,pfa_snapshot* out) noexcept {
    return admitted(a,[&]() -> plf_status {
        if (!out || out->struct_size != sizeof(*out)) return PLF_INVALID_ARGUMENT;
        pfa_snapshot value{};
        value.struct_size=sizeof(value);
        value.state=a->state;
        value.has_host=a->host?1u:0u;
        value.lifecycle_revision=a->revision;
        if (a->host) {
            value.platform.struct_size=sizeof(value.platform);
            const auto s=a->api->snapshot(a->host,&value.platform);
            if (s != PLF_OK) return s;
        }
        *out=value;
        return PLF_OK;
    });
}
plf_status shutdown_app(pfa_application* a,uint32_t ms) noexcept {
    return admitted(a,[&]() -> plf_status {
        if (!a->host) return PLF_INVALID_STATE;
        const auto s=a->api->destroy_checked(&a->host,ms);
        if (s != PLF_OK) return s;
        a->state=PFA_COLD;
        ++a->revision;
        return PLF_OK;
    });
}
plf_status destroy_app(pfa_application** handle,uint32_t ms) noexcept {
    if (!handle || !*handle) return PLF_INVALID_ARGUMENT;
    pfa_application* a=*handle;
    if (a->gate.test_and_set(std::memory_order_acquire)) return PLF_INVALID_STATE;
    if (a->host) {
        const auto s=a->api->destroy_checked(&a->host,ms);
        if (s != PLF_OK) {
            a->gate.clear(std::memory_order_release);
            return s;
        }
    }
    delete a;
    *handle=nullptr;
    return PLF_OK;
}
plf_status device_info(pfa_application* a,plp_device_info* out) noexcept {
    return admitted(a,[&]() -> plf_status {
        return ready(a)?a->api->device_info(a->host,out):PLF_INVALID_STATE;
    });
}
plf_status assess(pfa_application* a,uint64_t required,plp_feature_result* out) noexcept {
    return admitted(a,[&]() -> plf_status {
        return ready(a)?a->api->assess(a->host,required,out):PLF_INVALID_STATE;
    });
}
plf_status extended(pfa_application* a,const plp_resource_signal* signal,
                    plc_resource_budget_decision* out) noexcept {
    return admitted(a,[&]() -> plf_status {
        return ready(a)?a->api->evaluate_extended(a->host,signal,out):PLF_INVALID_STATE;
    });
}
plf_status apply_budget(pfa_application* a,const plc_resource_budget_decision* value) noexcept {
    return admitted(a,[&]() -> plf_status {
        return ready(a)?a->api->apply_budget(a->host,value):PLF_INVALID_STATE;
    });
}
plf_status module_recover(pfa_application* a,plf_string_view name,
                          const plc_recovery_request* req,plc_recovery_decision* out) noexcept {
    return admitted(a,[&]() -> plf_status {
        return ready(a)?a->api->recover_one(a->host,name,req,out):PLF_INVALID_STATE;
    });
}
const pfa_api_v1 table{
    sizeof(pfa_api_v1),PFA_ABI_MAJOR,PFA_ABI_MINOR,
    create_app,prepare,enter_foreground,standby,suspend_app,resume_app,
    module_register,module_activate,module_suspend,module_resume,
    module_stop,module_unregister,refresh,reconcile,snapshot,
    shutdown_app,destroy_app,
    device_info,assess,extended,apply_budget,module_recover
};
} // namespace
extern "C" const pfa_api_v1* pfa_get_api(uint32_t major,uint32_t minor) {
    return major==PFA_ABI_MAJOR && minor<=PFA_ABI_MINOR ? &table : nullptr;
}
