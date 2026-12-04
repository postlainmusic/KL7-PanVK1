#include "framework/activity/abi/postlain_activity.h"
#include <array>
#include <atomic>
#include <cstring>
#include <new>
#include <utility>

struct pft_session {
    struct activity {
        uint64_t id=0;
        char name[PFT_MAX_NAME_BYTES+1]{};
        char module[PFT_MAX_NAME_BYTES+1]{};
        size_t name_len=0,module_len=0;
        bool keep_background=false;
        pft_activity_state state=PFT_REGISTERED;
    };
    struct frame { uint64_t id=0; };
    std::atomic_flag gate=ATOMIC_FLAG_INIT;
    const pfa_api_v1* app_api=nullptr;
    pfa_application* app=nullptr;
    std::array<activity,PFT_MAX_ACTIVITIES> activities{};
    std::array<frame,PFT_MAX_STACK> stack{},saved_stack{};
    uint32_t count=0,depth=0,saved_depth=0;
    uint64_t current=0,saved_current=0,revision=0,saved_revision=0;
    bool has_saved=false;
};
namespace {
template<typename F> plf_status guarded(pft_session* s,F&& f) noexcept {
    if(!s)return PLF_INVALID_ARGUMENT;
    if(s->gate.test_and_set(std::memory_order_acquire))return PLF_INVALID_STATE;
    plf_status code=PLF_INTERNAL_ERROR;
    try{code=std::forward<F>(f)();}
    catch(const std::bad_alloc&){code=PLF_OUT_OF_MEMORY;}
    catch(...){code=PLF_INTERNAL_ERROR;}
    s->gate.clear(std::memory_order_release);
    return code;
}
bool valid(plf_string_view v,bool empty=false) noexcept {
    if(!v.size)return empty;
    if(!v.data||v.size>PFT_MAX_NAME_BYTES)return false;
    for(size_t i=0;i<v.size;++i) {
        const unsigned char c=static_cast<unsigned char>(v.data[i]);
        if(!((c>='a'&&c<='z')||(c>='A'&&c<='Z')||
             (c>='0'&&c<='9')||c=='.'||c=='-'||c=='_'))return false;
    }
    return true;
}
pft_session::activity* find(pft_session* s,uint64_t id) noexcept {
    for(uint32_t i=0;i<s->count;++i)if(s->activities[i].id==id)return &s->activities[i];
    return nullptr;
}
plf_string_view module(const pft_session::activity& a) noexcept {
    return {a.module,a.module_len};
}
plf_status activate(pft_session* s,pft_session::activity& a) noexcept {
    if(!a.module_len)return PLF_OK;
    return s->app_api->module_activate(s->app,module(a));
}
plf_status suspend_activity(pft_session* s,pft_session::activity& a) noexcept {
    if(!a.module_len||a.keep_background)return PLF_OK;
    return s->app_api->module_suspend(s->app,module(a));
}
plf_status resume_activity(pft_session* s,pft_session::activity& a) noexcept {
    if(!a.module_len||a.keep_background)return PLF_OK;
    return s->app_api->module_resume(s->app,module(a));
}
plf_status create(pfa_application* app,pft_session** out) noexcept {
    if(!out)return PLF_INVALID_ARGUMENT;
    *out=nullptr;
    if(!app)return PLF_INVALID_ARGUMENT;
    const auto* api=pfa_get_api(PFA_ABI_MAJOR,PFA_ABI_MINOR);
    if(!api||api->struct_size<sizeof(pfa_api_v1))return PLF_INCOMPATIBLE_SERVICE;
    auto* s=new(std::nothrow)pft_session();
    if(!s)return PLF_OUT_OF_MEMORY;
    s->app=app;s->app_api=api;
    *out=s;
    return PLF_OK;
}
plf_status destroy(pft_session** out) noexcept {
    if(!out||!*out)return PLF_INVALID_ARGUMENT;
    auto* s=*out;
    if(s->gate.test_and_set(std::memory_order_acquire))return PLF_INVALID_STATE;
    /* Borrowed app remains owned by host; this is session-intent teardown,
     * not implicit stopping of background tasks or external user apps. */
    delete s;*out=nullptr;return PLF_OK;
}
plf_status register_activity(pft_session* s,const pft_activity* a) noexcept {
    return guarded(s,[&]() -> plf_status {
        if(!a||a->struct_size!=sizeof(*a)||a->reserved||a->reserved2||
           !a->id||a->keep_background>1||
           !valid(a->name)||!valid(a->module_id,true))return PLF_INVALID_ARGUMENT;
        if(s->count>=PFT_MAX_ACTIVITIES)return PLF_QUEUE_FULL;
        if(find(s,a->id))return PLF_ALREADY_EXISTS;
        auto& entry=s->activities[s->count++];
        entry.id=a->id;entry.name_len=a->name.size;
        entry.module_len=a->module_id.size;
        std::memcpy(entry.name,a->name.data,a->name.size);
        if(a->module_id.size)
            std::memcpy(entry.module,a->module_id.data,a->module_id.size);
        entry.keep_background=a->keep_background!=0;
        return PLF_OK;
    });
}
plf_status enter(pft_session* s,uint64_t id) noexcept {
    return guarded(s,[&]() -> plf_status {
        auto* next=find(s,id);
        if(!next)return PLF_NOT_FOUND;
        if(s->current==id)return PLF_OK;
        if(s->current&&s->depth>=PFT_MAX_STACK)return PLF_QUEUE_FULL;
        /* Controller owns all module transitions. Avoid changing current
         * on failed module activation. */
        plf_status status=next->state==PFT_PAUSED?
                          resume_activity(s,*next):activate(s,*next);
        if(status!=PLF_OK)return status;
        auto* previous=find(s,s->current);
        if(previous) {
            status=suspend_activity(s,*previous);
            if(status!=PLF_OK) {
                if(!next->keep_background&&next->module_len)
                    (void)s->app_api->module_suspend(s->app,module(*next));
                return status;
            }
            s->stack[s->depth++]={previous->id};
            previous->state=PFT_STANDBY;
        }
        s->current=id;
        next->state=PFT_ACTIVE;
        ++s->revision;
        return PLF_OK;
    });
}
plf_status back(pft_session* s) noexcept {
    return guarded(s,[&]() -> plf_status {
        if(!s->current||!s->depth)return PLF_NOT_FOUND;
        auto* previous=find(s,s->stack[s->depth-1].id);
        auto* current=find(s,s->current);
        if(!previous||!current)return PLF_INVALID_STATE;
        plf_status status=previous->state==PFT_STANDBY?
                          resume_activity(s,*previous):activate(s,*previous);
        if(status!=PLF_OK)return status;
        status=suspend_activity(s,*current);
        if(status!=PLF_OK)return status;
        current->state=PFT_STANDBY;
        previous->state=PFT_ACTIVE;
        s->current=previous->id;
        --s->depth;
        ++s->revision;
        return PLF_OK;
    });
}
plf_status pause(pft_session* s) noexcept {
    return guarded(s,[&]() -> plf_status {
        auto* current=find(s,s->current);
        if(!current||current->state!=PFT_ACTIVE)return PLF_INVALID_STATE;
        const auto status=suspend_activity(s,*current);
        if(status!=PLF_OK)return status;
        current->state=PFT_PAUSED;
        ++s->revision;
        return PLF_OK;
    });
}
plf_status resume(pft_session* s) noexcept {
    return guarded(s,[&]() -> plf_status {
        auto* current=find(s,s->current);
        if(!current||current->state!=PFT_PAUSED)return PLF_INVALID_STATE;
        const auto status=resume_activity(s,*current);
        if(status!=PLF_OK)return status;
        current->state=PFT_ACTIVE;
        ++s->revision;
        return PLF_OK;
    });
}
plf_status snapshot(pft_session* s,pft_snapshot* out) noexcept {
    return guarded(s,[&]() -> plf_status {
        if(!out||out->struct_size!=sizeof(*out))return PLF_INVALID_ARGUMENT;
        auto* current=find(s,s->current);
        *out={sizeof(*out),s->count,s->depth,
              current?current->state:static_cast<uint32_t>(PFT_REGISTERED),
              s->current,s->revision,s->saved_revision};
        return PLF_OK;
    });
}
plf_status checkpoint(pft_session* s) noexcept {
    return guarded(s,[&]() -> plf_status {
        if(!s->current)return PLF_INVALID_STATE;
        s->saved_depth=s->depth;s->saved_current=s->current;
        for(uint32_t i=0;i<s->depth;++i)s->saved_stack[i]=s->stack[i];
        s->saved_revision=s->revision;s->has_saved=true;
        return PLF_OK;
    });
}
plf_status restore(pft_session* s) noexcept {
    return guarded(s,[&]() -> plf_status {
        if(!s->has_saved)return PLF_NOT_FOUND;
        auto* restored=find(s,s->saved_current);
        if(!restored)return PLF_INVALID_STATE;
        if(s->current!=s->saved_current) {
            const auto status=activate(s,*restored);
            if(status!=PLF_OK)return status;
            auto* previous=find(s,s->current);
            if(previous) {
                const auto paused=suspend_activity(s,*previous);
                if(paused!=PLF_OK)return paused;
                previous->state=PFT_STANDBY;
            }
        }
        s->current=s->saved_current;
        s->depth=s->saved_depth;
        for(uint32_t i=0;i<s->depth;++i)s->stack[i]=s->saved_stack[i];
        restored->state=PFT_ACTIVE;
        ++s->revision;
        return PLF_OK;
    });
}
const pft_api_v1 api{
    sizeof(pft_api_v1),PFT_ABI_MAJOR,PFT_ABI_MINOR,
    create,destroy,register_activity,enter,back,pause,resume,
    snapshot,checkpoint,restore
};
} // namespace
extern "C" const pft_api_v1* pft_get_api(uint32_t major,uint32_t minor) {
    return major==PFT_ABI_MAJOR&&minor<=PFT_ABI_MINOR?&api:nullptr;
}
