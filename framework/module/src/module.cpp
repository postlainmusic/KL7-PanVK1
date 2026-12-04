#include "framework/module/abi/postlain_module_framework.h"
#include <array>
#include <atomic>
#include <cstring>
#include <new>
#include <utility>

struct pfm_registry {
    struct record {
        char name[PFM_MAX_NAME_BYTES+1]{};
        size_t length=0;
        pfm_kind kind=0;
        plm_version version{};
        bool active_request=false;
    };
    std::atomic_flag gate=ATOMIC_FLAG_INIT;
    pfa_application* app=nullptr;
    const pfa_api_v1* api=nullptr;
    std::array<record,PFM_MAX_MODULES> records{};
    uint32_t count=0,active_requests=0;
    uint64_t revision=0,rejected=0;
};
namespace {
template<typename F> plf_status guarded(pfm_registry* r,F&& f) noexcept {
    if(!r)return PLF_INVALID_ARGUMENT;
    if(r->gate.test_and_set(std::memory_order_acquire))return PLF_INVALID_STATE;
    plf_status status=PLF_INTERNAL_ERROR;
    try{status=std::forward<F>(f)();}
    catch(const std::bad_alloc&){status=PLF_OUT_OF_MEMORY;}
    catch(...){status=PLF_INTERNAL_ERROR;}
    r->gate.clear(std::memory_order_release);
    return status;
}
bool valid(plf_string_view name) noexcept {
    if(!name.data||!name.size||name.size>PFM_MAX_NAME_BYTES)return false;
    for(size_t i=0;i<name.size;++i) {
        const unsigned char c=static_cast<unsigned char>(name.data[i]);
        if(!((c>='a'&&c<='z')||(c>='A'&&c<='Z')||
             (c>='0'&&c<='9')||c=='-'||c=='_'||c=='.'))return false;
    }
    return true;
}
pfm_registry::record* find(pfm_registry* r,plf_string_view name) noexcept {
    for(auto& rec:r->records)
        if(rec.length==name.size && rec.length &&
           !std::memcmp(rec.name,name.data,name.size))return &rec;
    return nullptr;
}
plf_status create(pfa_application* app,pfm_registry** out) noexcept {
    if(!out)return PLF_INVALID_ARGUMENT;
    *out=nullptr;
    if(!app)return PLF_INVALID_ARGUMENT;
    const auto* api=pfa_get_api(PFA_ABI_MAJOR,PFA_ABI_MINOR);
    if(!api||api->struct_size<sizeof(pfa_api_v1))return PLF_INCOMPATIBLE_SERVICE;
    auto* r=new(std::nothrow)pfm_registry();
    if(!r)return PLF_OUT_OF_MEMORY;
    r->app=app;r->api=api;
    *out=r;
    return PLF_OK;
}
plf_status destroy(pfm_registry** out) noexcept {
    if(!out||!*out)return PLF_INVALID_ARGUMENT;
    auto* r=*out;
    if(r->gate.test_and_set(std::memory_order_acquire))return PLF_INVALID_STATE;
    if(r->count) {
        r->gate.clear(std::memory_order_release);
        return PLF_INVALID_STATE;
    }
    delete r;*out=nullptr;
    return PLF_OK;
}
plf_status register_module(pfm_registry* r,const pfm_manifest* manifest) noexcept {
    return guarded(r,[&]() -> plf_status {
        if(!manifest||manifest->struct_size!=sizeof(*manifest)||
           manifest->kind<PFM_ESSENTIAL||manifest->kind>PFM_EXTENSION||
           !valid(manifest->descriptor.module_id)||
           manifest->descriptor.dependency_count>PFM_MAX_DEPENDENCIES||
           manifest->descriptor.contract_major!=PLM_CONTRACT_MAJOR||
           manifest->descriptor.contract_minor>PLM_CONTRACT_MINOR) {
            ++r->rejected;return PLF_INVALID_ARGUMENT;
        }
        if(find(r,manifest->descriptor.module_id)) {
            ++r->rejected;return PLF_ALREADY_EXISTS;
        }
        if(r->count>=PFM_MAX_MODULES) {
            ++r->rejected;return PLF_QUEUE_FULL;
        }
        /* Controller validates dependency graph, versions and capabilities.
         * Store only local ownership metadata, never a second graph. */
        const auto status=r->api->module_register(r->app,&manifest->descriptor);
        if(status!=PLF_OK) {
            ++r->rejected;return status;
        }
        for(auto& rec:r->records)if(!rec.length) {
            rec.length=manifest->descriptor.module_id.size;
            std::memcpy(rec.name,manifest->descriptor.module_id.data,rec.length);
            rec.kind=manifest->kind;
            rec.version=manifest->descriptor.module_version;
            ++r->count;++r->revision;
            return PLF_OK;
        }
        return PLF_INTERNAL_ERROR;
    });
}
plf_status activate(pfm_registry* r,plf_string_view name) noexcept {
    return guarded(r,[&]() -> plf_status {
        if(!valid(name))return PLF_INVALID_ARGUMENT;
        auto* rec=find(r,name);
        if(!rec)return PLF_NOT_FOUND;
        const auto status=r->api->module_activate(r->app,name);
        if(status==PLF_OK && !rec->active_request) {
            rec->active_request=true;++r->active_requests;++r->revision;
        }
        return status;
    });
}
plf_status suspend_module(pfm_registry* r,plf_string_view name) noexcept {
    return guarded(r,[&]() -> plf_status {
        if(!valid(name))return PLF_INVALID_ARGUMENT;
        auto* rec=find(r,name);
        if(!rec)return PLF_NOT_FOUND;
        const auto status=r->api->module_suspend(r->app,name);
        if(status==PLF_OK&&rec->active_request) {
            rec->active_request=false;--r->active_requests;++r->revision;
        }
        return status;
    });
}
plf_status resume_module(pfm_registry* r,plf_string_view name) noexcept {
    return guarded(r,[&]() -> plf_status {
        if(!valid(name))return PLF_INVALID_ARGUMENT;
        auto* rec=find(r,name);
        if(!rec)return PLF_NOT_FOUND;
        const auto status=r->api->module_resume(r->app,name);
        if(status==PLF_OK&&!rec->active_request) {
            rec->active_request=true;++r->active_requests;++r->revision;
        }
        return status;
    });
}
plf_status unregister_module(pfm_registry* r,plf_string_view name) noexcept {
    return guarded(r,[&]() -> plf_status {
        if(!valid(name))return PLF_INVALID_ARGUMENT;
        auto* rec=find(r,name);
        if(!rec)return PLF_NOT_FOUND;
        const auto status=r->api->module_unregister(r->app,name);
        if(status!=PLF_OK)return status;
        if(rec->active_request)--r->active_requests;
        *rec=pfm_registry::record{};
        --r->count;++r->revision;
        return PLF_OK;
    });
}
plf_status snapshot(pfm_registry* r,pfm_snapshot* out) noexcept {
    return guarded(r,[&]() -> plf_status {
        if(!out||out->struct_size!=sizeof(*out))return PLF_INVALID_ARGUMENT;
        *out={sizeof(*out),r->count,r->active_requests,0,r->revision,r->rejected};
        return PLF_OK;
    });
}
plf_status profile(pfm_registry* r,plf_string_view id,pfm_module_profile* out) noexcept {
    return guarded(r,[&]() -> plf_status {
        if(!valid(id)||!out||out->struct_size!=sizeof(*out))return PLF_INVALID_ARGUMENT;
        const auto* entry=find(r,id);
        if(!entry)return PLF_NOT_FOUND;
        *out={sizeof(*out),entry->kind,{entry->name,entry->length},
              entry->version,1,entry->active_request?1u:0u};
        return PLF_OK;
    });
}
plf_status activate_essential(pfm_registry* r) noexcept {
    return guarded(r,[&]() -> plf_status {
        /* Controller remains responsible for dependency order, capability
         * validation and rollback; repeated activate is idempotent there. */
        for(auto& entry:r->records){
            if(!entry.length||entry.kind!=PFM_ESSENTIAL||entry.active_request)continue;
            const plf_string_view name{entry.name,entry.length};
            const auto status=r->api->module_activate(r->app,name);
            if(status!=PLF_OK)return status;
            entry.active_request=true;
            ++r->active_requests;++r->revision;
        }
        return PLF_OK;
    });
}
plf_status stop(pfm_registry* r,plf_string_view name,uint32_t timeout) noexcept {
    return guarded(r,[&]() -> plf_status {
        if(!valid(name))return PLF_INVALID_ARGUMENT;
        auto* entry=find(r,name);
        if(!entry)return PLF_NOT_FOUND;
        const auto status=r->api->module_stop(r->app,name,timeout);
        if(status==PLF_OK&&entry->active_request){
            entry->active_request=false;
            --r->active_requests;++r->revision;
        }
        return status;
    });
}
const pfm_api_v1 api{
    sizeof(pfm_api_v1),PFM_ABI_MAJOR,PFM_ABI_MINOR,
    create,destroy,register_module,activate,suspend_module,resume_module,
    unregister_module,snapshot,profile,activate_essential,stop
};
} // namespace
extern "C" const pfm_api_v1* pfm_get_api(uint32_t major,uint32_t minor) {
    return major==PFM_ABI_MAJOR&&minor<=PFM_ABI_MINOR?&api:nullptr;
}
