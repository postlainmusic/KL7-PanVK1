#include "framework/reliability/abi/postlain_reliability.h"
#include <array>
#include <atomic>
#include <cstring>
#include <new>
#include <utility>

struct pfx_reliability {
    struct service {
        char name[PFX_MAX_NAME_BYTES+1]{};
        size_t size=0;
        uint32_t max_attempts=0,attempts=0;
        plf_status last_status=PLF_OK;
        uint64_t backoff=0,max_backoff=0,last_failure=0;
        uint64_t failures=0,recoveries=0;
        bool has_failure=false;
    };
    std::atomic_flag gate=ATOMIC_FLAG_INIT;
    std::array<service,PFX_MAX_CIRCUITS> services{};
    uint32_t count=0;
    uint64_t diagnostics=0,dropped=0,latest=0;
    uint32_t log_count=0;
    bool safe=false;
    struct log_entry {
        uint32_t category=0,code=0;
        uint64_t timestamp=0,correlation=0;
        char label[48]{};
    };
    std::array<log_entry,128> logs{};
};
namespace {
template<typename F> plf_status guarded(pfx_reliability* r,F&& f) noexcept {
    if(!r) return PLF_INVALID_ARGUMENT;
    if(r->gate.test_and_set(std::memory_order_acquire)) return PLF_INVALID_STATE;
    plf_status status=PLF_INTERNAL_ERROR;
    try { status=std::forward<F>(f)(); }
    catch(const std::bad_alloc&) { status=PLF_OUT_OF_MEMORY; }
    catch(...) { status=PLF_INTERNAL_ERROR; }
    r->gate.clear(std::memory_order_release);
    return status;
}
bool valid(plf_string_view name) noexcept {
    if(!name.data||!name.size||name.size>PFX_MAX_NAME_BYTES) return false;
    for(size_t i=0;i<name.size;++i) {
        const unsigned char c=static_cast<unsigned char>(name.data[i]);
        if(!((c>='a'&&c<='z')||(c>='A'&&c<='Z')||
             (c>='0'&&c<='9')||c=='.'||c=='-'||c=='_')) return false;
    }
    return true;
}
pfx_reliability::service* find(pfx_reliability* r,plf_string_view key) noexcept {
    for(uint32_t i=0;i<r->count;++i) {
        auto& s=r->services[i];
        if(s.size==key.size&&!std::memcmp(s.name,key.data,key.size)) return &s;
    }
    return nullptr;
}
plf_status create(pfx_reliability** out) noexcept {
    if(!out) return PLF_INVALID_ARGUMENT;
    *out=new(std::nothrow) pfx_reliability();
    return *out?PLF_OK:PLF_OUT_OF_MEMORY;
}
plf_status destroy(pfx_reliability** out) noexcept {
    if(!out||!*out) return PLF_INVALID_ARGUMENT;
    auto* r=*out;
    if(r->gate.test_and_set(std::memory_order_acquire)) return PLF_INVALID_STATE;
    delete r;
    *out=nullptr;
    return PLF_OK;
}
plf_status register_service(pfx_reliability* r,const pfx_service_policy* p) noexcept {
    return guarded(r,[&]() -> plf_status {
        if(!p||p->struct_size!=sizeof(*p)||!valid(p->service)||
           !p->max_attempts||p->max_attempts>100||
           !p->base_backoff_ticks||!p->max_backoff_ticks||
           p->base_backoff_ticks>p->max_backoff_ticks)
            return PLF_INVALID_ARGUMENT;
        if(find(r,p->service)) return PLF_ALREADY_EXISTS;
        if(r->count>=PFX_MAX_CIRCUITS) return PLF_QUEUE_FULL;
        auto& s=r->services[r->count++];
        s.size=p->service.size;
        std::memcpy(s.name,p->service.data,s.size);
        s.max_attempts=p->max_attempts;
        s.backoff=p->base_backoff_ticks;
        s.max_backoff=p->max_backoff_ticks;
        return PLF_OK;
    });
}
plf_status failure(pfx_reliability* r,plf_string_view key,
                   plf_status error,uint64_t tick) noexcept {
    return guarded(r,[&]() -> plf_status {
        if(!valid(key)||error==PLF_OK) return PLF_INVALID_ARGUMENT;
        auto* s=find(r,key);
        if(!s) return PLF_NOT_FOUND;
        if(s->has_failure&&tick<s->last_failure) return PLF_INVALID_STATE;
        if(s->attempts==UINT32_MAX||s->failures==UINT64_MAX) return PLF_INVALID_STATE;
        ++s->attempts;
        ++s->failures;
        s->last_status=error;
        s->last_failure=tick;
        s->has_failure=true;
        return PLF_OK;
    });
}
plf_status success(pfx_reliability* r,plf_string_view key) noexcept {
    return guarded(r,[&]() -> plf_status {
        if(!valid(key)) return PLF_INVALID_ARGUMENT;
        auto* s=find(r,key);
        if(!s) return PLF_NOT_FOUND;
        if(s->has_failure) {
            if(s->recoveries==UINT64_MAX) return PLF_INVALID_STATE;
            ++s->recoveries;
        }
        s->attempts=0;
        s->last_status=PLF_OK;
        s->last_failure=0;
        s->has_failure=false;
        return PLF_OK;
    });
}
plf_status decide(pfx_reliability* r,plf_string_view key,uint64_t tick,
                  uint32_t safety,uint32_t dependencies,
                  plc_recovery_decision* out) noexcept {
    return guarded(r,[&]() -> plf_status {
        if(!valid(key)||safety>1||dependencies>1||
           !out||out->struct_size!=sizeof(*out)) return PLF_INVALID_ARGUMENT;
        auto* s=find(r,key);
        if(!s) return PLF_NOT_FOUND;
        if(s->has_failure&&tick<s->last_failure) return PLF_INVALID_STATE;
        /* Controller's existing policy is authoritative; no second
         * backoff/circuit implementation here. */
        plc_recovery_request request{};
        request.struct_size=sizeof(request);
        request.attempt=s->attempts;
        request.max_attempts=s->max_attempts;
        request.safety_allowed=safety;
        request.dependencies_ready=dependencies;
        request.now_tick=tick;
        request.last_failure_tick=s->has_failure?s->last_failure:0;
        request.base_backoff_ticks=s->backoff;
        request.max_backoff_ticks=s->max_backoff;
        return plc_lifecycle_recovery(&request,out);
    });
}
plf_status snapshot(pfx_reliability* r,plf_string_view key,
                    pfx_service_snapshot* out) noexcept {
    return guarded(r,[&]() -> plf_status {
        if(!valid(key)||!out||out->struct_size!=sizeof(*out)) return PLF_INVALID_ARGUMENT;
        const auto* s=find(r,key);
        if(!s) return PLF_NOT_FOUND;
        *out={sizeof(*out),s->attempts,s->last_status,0,
              s->last_failure,s->failures,s->recoveries};
        return PLF_OK;
    });
}
plf_status log(pfx_reliability* r,const pfx_diagnostic* d) noexcept {
    return guarded(r,[&]() -> plf_status {
        if(!d||d->struct_size!=sizeof(*d)||d->privacy_class>PFX_PRIVACY_SECRET||
           (d->category_name.size&&!d->category_name.data)||
           d->timestamp_ns<r->latest)return PLF_INVALID_ARGUMENT;
        if(r->diagnostics==UINT64_MAX)return PLF_INVALID_STATE;
        ++r->diagnostics;r->latest=d->timestamp_ns;
        if(d->privacy_class==PFX_PRIVACY_SECRET) {
            ++r->dropped;return PLF_OK;
        }
        auto& e=r->logs[static_cast<size_t>((r->diagnostics-1)%r->logs.size())];
        e={};e.category=d->category;e.code=d->code;
        e.timestamp=d->timestamp_ns;e.correlation=d->correlation_id;
        /* Name is untrusted: never log arbitrary payload or PII.
         * Only fixed public ASCII identifier characters are retained. */
        if(d->privacy_class==PFX_PRIVACY_PUBLIC) {
            const size_t n=d->category_name.size<47?d->category_name.size:47;
            for(size_t i=0;i<n;++i) {
                const unsigned char c=static_cast<unsigned char>(d->category_name.data[i]);
                if((c>='a'&&c<='z')||(c>='A'&&c<='Z')||
                   (c>='0'&&c<='9')||c=='_'||c=='.'||c=='-')
                    e.label[i]=static_cast<char>(c);
            }
        }
        if(r->log_count<r->logs.size())++r->log_count;
        return PLF_OK;
    });
}
plf_status log_snapshot(pfx_reliability* r,pfx_log_snapshot* out) noexcept {
    return guarded(r,[&]() -> plf_status {
        if(!out||out->struct_size!=sizeof(*out))return PLF_INVALID_ARGUMENT;
        *out={sizeof(*out),
              static_cast<uint32_t>(r->diagnostics>UINT32_MAX?UINT32_MAX:r->diagnostics),
              r->log_count,
              static_cast<uint32_t>(r->dropped>UINT32_MAX?UINT32_MAX:r->dropped),
              r->latest};
        return PLF_OK;
    });
}
plf_status safe_mode(pfx_reliability* r,uint32_t enabled,
                     pfx_safe_mode_handler handler,void* user) noexcept {
    return guarded(r,[&]() -> plf_status {
        if(enabled>1||(enabled&&!handler))return PLF_INVALID_ARGUMENT;
        if(r->safe==(enabled!=0))return PLF_OK;
        if(enabled) {
            bool evidence=false;
            for(uint32_t i=0;i<r->count;++i)
                if(r->services[i].has_failure){evidence=true;break;}
            if(!evidence)return PLF_INVALID_STATE;
        }
        if(handler) {
            try{handler(user,enabled);}catch(...){return PLF_INTERNAL_ERROR;}
        }
        r->safe=enabled!=0;
        return PLF_OK;
    });
}
plf_status safe_mode_get(pfx_reliability* r,uint32_t* out) noexcept {
    return guarded(r,[&]() -> plf_status {
        if(!out)return PLF_INVALID_ARGUMENT;
        *out=r->safe?1u:0u;return PLF_OK;
    });
}
plf_status inject_failure(pfx_reliability* r,plf_string_view name,
                          plf_status error,uint64_t tick,uint32_t authorization) noexcept {
    if(authorization!=0x50465831u)return PLF_INVALID_STATE;
    return failure(r,name,error,tick);
}
const pfx_api_v1 api{
    sizeof(pfx_api_v1),PFX_ABI_MAJOR,PFX_ABI_MINOR,
    create,destroy,register_service,failure,success,decide,snapshot,
    log,log_snapshot,safe_mode,safe_mode_get,inject_failure
};
} // namespace
extern "C" const pfx_api_v1* pfx_get_api(uint32_t major,uint32_t minor) {
    return major==PFX_ABI_MAJOR&&minor<=PFX_ABI_MINOR?&api:nullptr;
}
