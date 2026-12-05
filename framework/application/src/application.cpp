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
    std::atomic<uint32_t> live_experiences{0};
};

struct pfa_experience {
    std::atomic_flag gate=ATOMIC_FLAG_INIT;
    pfa_application* owner=nullptr;
    const ple_api_v1* kernel=nullptr;
    const pxc_api_v1* composer=nullptr;
    ple_engine* experience=nullptr;
    pxc_runtime* composition=nullptr;
    bool attached=false;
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
        return ready(a) ? a->api->refresh_capabilities(a->host) : static_cast<plf_status>(PLF_INVALID_STATE);
    });
}
plf_status reconcile(pfa_application* a,const plp_resource_signal* signal,
                     plc_controller_adaptation* decision) noexcept {
    return admitted(a,[&]() -> plf_status {
        return ready(a) ? a->api->reconcile(a->host,signal,decision) : static_cast<plf_status>(PLF_INVALID_STATE);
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
        if (a->live_experiences) return PLF_INVALID_STATE;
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
    if (a->live_experiences) {
        a->gate.clear(std::memory_order_release);
        return PLF_INVALID_STATE;
    }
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
        return ready(a)?a->api->device_info(a->host,out):static_cast<plf_status>(PLF_INVALID_STATE);
    });
}
plf_status assess(pfa_application* a,uint64_t required,plp_feature_result* out) noexcept {
    return admitted(a,[&]() -> plf_status {
        return ready(a)?a->api->assess(a->host,required,out):static_cast<plf_status>(PLF_INVALID_STATE);
    });
}
plf_status extended(pfa_application* a,const plp_resource_signal* signal,
                    plc_resource_budget_decision* out) noexcept {
    return admitted(a,[&]() -> plf_status {
        return ready(a)?a->api->evaluate_extended(a->host,signal,out):static_cast<plf_status>(PLF_INVALID_STATE);
    });
}
plf_status apply_budget(pfa_application* a,const plc_resource_budget_decision* value) noexcept {
    return admitted(a,[&]() -> plf_status {
        return ready(a)?a->api->apply_budget(a->host,value):static_cast<plf_status>(PLF_INVALID_STATE);
    });
}
plf_status module_recover(pfa_application* a,plf_string_view name,
                          const plc_recovery_request* req,plc_recovery_decision* out) noexcept {
    return admitted(a,[&]() -> plf_status {
        return ready(a)?a->api->recover_one(a->host,name,req,out):static_cast<plf_status>(PLF_INVALID_STATE);
    });
}

plf_status experience_create(pfa_application* a,const pfa_experience_config* c,
                             pfa_experience** out) noexcept {
    if(!out)return PLF_INVALID_ARGUMENT;
    *out=nullptr;
    return admitted(a,[&]() -> plf_status {
        if(!ready(a)||!c||c->struct_size!=sizeof(*c)||
           c->reserved[0]||c->reserved[1]||!c->event_capacity||
           c->event_capacity>PLE_MAX_EVENTS||
           !c->width||!c->height||c->width>8192||c->height>8192||
           !c->max_nodes||c->max_nodes>PXC_MAX_NODES||
           !c->max_motions||c->max_motions>PXC_MAX_MOTIONS||
           !c->max_voices||c->max_voices>PXC_MAX_VOICES||
           c->sample_rate<8000||c->sample_rate>192000||
           !c->memory_budget_bytes||a->live_experiences==UINT32_MAX)
            return PLF_INVALID_ARGUMENT;
        const auto* e=ple_get_api(PLE_ABI_MAJOR,PLE_ABI_MINOR);
        const auto* p=pxc_get_api(PXC_ABI_MAJOR,PXC_ABI_MINOR);
        if(!e||!p||e->struct_size<sizeof(ple_api_v1)||
           p->struct_size<sizeof(pxc_api_v1))return PLF_INCOMPATIBLE_SERVICE;
        auto* session=new(std::nothrow)pfa_experience();
        if(!session)return PLF_OUT_OF_MEMORY;
        session->owner=a;session->kernel=e;session->composer=p;
        ple_create_options options{};
        options.struct_size=sizeof(options);options.event_capacity=c->event_capacity;
        options.frame_budget_ns=c->frame_budget_ns;
        options.memory_budget_bytes=c->memory_budget_bytes;
        options.platform_host=a->host;
        auto status=e->create(&options,&session->experience);
        if(status==PLF_OK)status=e->prepare(session->experience);
        if(status==PLF_OK){
            pxc_config config{};
            config.struct_size=sizeof(config);
            config.width=c->width;config.height=c->height;
            config.max_nodes=c->max_nodes;config.max_motions=c->max_motions;
            config.max_voices=c->max_voices;config.sample_rate=c->sample_rate;
            config.memory_budget_bytes=c->memory_budget_bytes;
            config.experience=session->experience;
            status=p->create(&config,&session->composition);
        }
        if(status!=PLF_OK){
            if(session->composition)(void)p->destroy_checked(&session->composition);
            if(session->experience)(void)e->destroy_checked(&session->experience);
            delete session;return status;
        }
        ++a->live_experiences;
        *out=session;return PLF_OK;
    });
}
template<typename F> plf_status session_call(pfa_experience* s,F&& fn) noexcept {
    if(!s)return PLF_INVALID_ARGUMENT;
    if(s->gate.test_and_set(std::memory_order_acquire))return PLF_INVALID_STATE;
    plf_status result=PLF_INTERNAL_ERROR;
    try{result=std::forward<F>(fn)();}catch(...){result=PLF_INTERNAL_ERROR;}
    s->gate.clear(std::memory_order_release);return result;
}
plf_status experience_destroy(pfa_experience** out) noexcept {
    if(!out||!*out)return PLF_INVALID_ARGUMENT;
    auto* s=*out;
    if(s->gate.test_and_set(std::memory_order_acquire))return PLF_INVALID_STATE;
    if(s->composition){
        const auto result=s->composer->destroy_checked(&s->composition);
        if(result!=PLF_OK){s->gate.clear(std::memory_order_release);return result;}
    }
    if(s->experience){
        if(s->attached){
            const auto d=s->kernel->detach_surface(s->experience);
            if(d!=PLF_OK){s->gate.clear(std::memory_order_release);return d;}
            s->attached=false;
        }
        const auto stop=s->kernel->stop(s->experience);
        if(stop!=PLF_OK){s->gate.clear(std::memory_order_release);return stop;}
        const auto result=s->kernel->destroy_checked(&s->experience);
        if(result!=PLF_OK){s->gate.clear(std::memory_order_release);return result;}
    }
    --s->owner->live_experiences;
    delete s;*out=nullptr;return PLF_OK;
}
plf_status experience_attach(pfa_experience* s,const ple_surface* surface) noexcept {
    return session_call(s,[&]() -> plf_status {
        if(s->attached)return PLF_INVALID_STATE;
        const auto result=s->kernel->attach_surface(s->experience,surface);
        if(result==PLF_OK)s->attached=true;
        return result;
    });
}
plf_status experience_detach(pfa_experience* s) noexcept {
    return session_call(s,[&]() -> plf_status {
        if(!s->attached)return PLF_INVALID_STATE;
        const auto result=s->kernel->detach_surface(s->experience);
        if(result==PLF_OK)s->attached=false;
        return result;
    });
}
plf_status experience_activate(pfa_experience* s) noexcept {
    return session_call(s,[&](){return s->kernel->activate(s->experience);});
}
plf_status experience_suspend(pfa_experience* s) noexcept {
    return session_call(s,[&](){return s->kernel->suspend(s->experience);});
}
plf_status experience_resume(pfa_experience* s) noexcept {
    return session_call(s,[&](){return s->kernel->resume(s->experience);});
}
plf_status experience_snapshot(pfa_experience* s,pfa_experience_snapshot* out) noexcept {
    return session_call(s,[&]() -> plf_status {
        if(!out||out->struct_size!=sizeof(*out))return PLF_INVALID_ARGUMENT;
        pfa_experience_snapshot value{};
        value.struct_size=sizeof(value);
        value.kernel.struct_size=sizeof(value.kernel);
        value.composition.struct_size=sizeof(value.composition);
        auto result=s->kernel->snapshot(s->experience,&value.kernel);
        if(result!=PLF_OK)return result;
        result=s->composer->qualification(s->composition,&value.composition);
        if(result==PLF_OK)*out=value;
        return result;
    });
}
plf_status experience_render(pfa_experience* s,uint64_t now,pxc_frame* out) noexcept {
    return session_call(s,[&]() -> plf_status {
        auto status=s->composer->timeline_tick(s->composition,now);
        if(status!=PLF_OK)return status;
        return s->composer->render(s->composition,out);
    });
}
plf_status experience_present(pfa_experience* s,uint64_t now) noexcept {
    return session_call(s,[&](){return s->composer->present(s->composition,now);});
}
plf_status experience_borrow(pfa_experience* s,pxc_runtime** out) noexcept {
    return session_call(s,[&]() -> plf_status {
        if(!out)return PLF_INVALID_ARGUMENT;
        *out=s->composition;return PLF_OK;
    });
}
const pfa_api_v1 table{
    sizeof(pfa_api_v1),PFA_ABI_MAJOR,PFA_ABI_MINOR,
    create_app,prepare,enter_foreground,standby,suspend_app,resume_app,
    module_register,module_activate,module_suspend,module_resume,
    module_stop,module_unregister,refresh,reconcile,snapshot,
    shutdown_app,destroy_app,
    device_info,assess,extended,apply_budget,module_recover,
    experience_create,experience_destroy,experience_attach,experience_detach,
    experience_activate,experience_suspend,experience_resume,experience_snapshot,
    experience_render,experience_present,experience_borrow
};
} // namespace
extern "C" const pfa_api_v1* pfa_get_api(uint32_t major,uint32_t minor) {
    return major==PFA_ABI_MAJOR && minor<=PFA_ABI_MINOR ? &table : nullptr;
}
