#include "framework/settings/abi/postlain_settings.h"
#include <array>
#include <atomic>
#include <cmath>
#include <cstring>
#include <new>
#include <utility>

struct pfs_settings {
    struct definition {
        char name[PFS_MAX_NAME_BYTES+1]{};
        size_t size=0;
        pfi_value fallback{}, minimum{}, maximum{};
        uint64_t required=0;
    };
    std::atomic_flag gate=ATOMIC_FLAG_INIT;
    const pfi_api_v1* information=nullptr;
    pfi_store* store=nullptr;
    std::array<definition,PFS_MAX_DEFINITIONS> definitions{};
    uint32_t count=0;
    struct undo_entry {
        uint64_t token=0,revision=0,required=0;
        char key[PFI_MAX_KEY_BYTES+1]{};
        size_t key_length=0;
        bool existed=false;
        pfi_value previous{};
    };
    struct dependency {
        uint32_t source=0,target=0;
        pfi_value required{};
    };
    std::array<dependency,128> dependencies{};
    uint32_t dependency_count=0;
    std::array<undo_entry,32> history{};
    uint64_t next_token=1;
};
namespace {
template<typename F> plf_status guarded(pfs_settings* s,F&& f) noexcept {
    if(!s) return PLF_INVALID_ARGUMENT;
    if(s->gate.test_and_set(std::memory_order_acquire)) return PLF_INVALID_STATE;
    plf_status result=PLF_INTERNAL_ERROR;
    try { result=std::forward<F>(f)(); }
    catch(const std::bad_alloc&) { result=PLF_OUT_OF_MEMORY; }
    catch(...) { result=PLF_INTERNAL_ERROR; }
    s->gate.clear(std::memory_order_release);
    return result;
}
bool key_valid(plf_string_view key,size_t maximum) noexcept {
    if(!key.data||!key.size||key.size>maximum) return false;
    for(size_t i=0;i<key.size;++i) {
        const unsigned char c=static_cast<unsigned char>(key.data[i]);
        if(!((c>='a'&&c<='z')||(c>='A'&&c<='Z')||
             (c>='0'&&c<='9')||c=='.'||c=='_'||c=='-')) return false;
    }
    return true;
}
bool value_valid(const pfi_value& value) noexcept {
    if(value.struct_size!=sizeof(value)) return false;
    if(value.kind==PFI_BOOL) return value.data.boolean<=1;
    if(value.kind==PFI_I64) return true;
    return value.kind==PFI_F64&&std::isfinite(value.data.f64);
}
double numeric(const pfi_value& v) noexcept {
    if(v.kind==PFI_BOOL) return static_cast<double>(v.data.boolean);
    if(v.kind==PFI_I64) return static_cast<double>(v.data.i64);
    return v.data.f64;
}
bool constrained(const pfs_settings::definition& d,const pfi_value& v) noexcept {
    if(!value_valid(v)||v.kind!=d.fallback.kind) return false;
    if(v.kind==PFI_I64)
        return v.data.i64>=d.minimum.data.i64 && v.data.i64<=d.maximum.data.i64;
    return numeric(v)>=numeric(d.minimum)&&numeric(v)<=numeric(d.maximum);
}
const pfs_settings::definition* find(const pfs_settings* s,plf_string_view key) noexcept {
    for(uint32_t i=0;i<s->count;++i) {
        const auto& d=s->definitions[i];
        if(d.size==key.size && !std::memcmp(d.name,key.data,key.size)) return &d;
    }
    return nullptr;
}
bool storage_key(pfs_scope scope,plf_string_view profile,plf_string_view name,
                 char (&key)[PFI_MAX_KEY_BYTES+1],plf_string_view* out) noexcept {
    if(scope<PFS_GLOBAL||scope>PFS_ACTIVITY ||
       !key_valid(name,PFS_MAX_NAME_BYTES)) return false;
    if(scope==PFS_GLOBAL) profile={"global",6};
    if(!key_valid(profile,PFS_MAX_PROFILE_BYTES)) return false;
    size_t offset=0;
    key[offset++]=static_cast<char>('0'+scope);
    key[offset++]='/';
    std::memcpy(key+offset,profile.data,profile.size);
    offset+=profile.size;
    key[offset++]='/';
    std::memcpy(key+offset,name.data,name.size);
    offset+=name.size;
    key[offset]=0;
    *out={key,offset};
    return true;
}
plf_status create(pfs_settings** out) noexcept {
    if(!out) return PLF_INVALID_ARGUMENT;
    *out=nullptr;
    const auto* api=pfi_get_api(PFI_ABI_MAJOR,PFI_ABI_MINOR);
    if(!api||api->struct_size<sizeof(pfi_api_v1)) return PLF_INVALID_STATE;
    auto* s=new(std::nothrow) pfs_settings();
    if(!s) return PLF_OUT_OF_MEMORY;
    s->information=api;
    const auto status=api->create(PFI_MAX_ENTRIES,&s->store);
    if(status!=PLF_OK) { delete s; return status; }
    *out=s;
    return PLF_OK;
}
plf_status destroy(pfs_settings** handle) noexcept {
    if(!handle||!*handle) return PLF_INVALID_ARGUMENT;
    auto* s=*handle;
    if(s->gate.test_and_set(std::memory_order_acquire)) return PLF_INVALID_STATE;
    const auto status=s->information->destroy_checked(&s->store);
    if(status!=PLF_OK) { s->gate.clear(std::memory_order_release); return status; }
    delete s;
    *handle=nullptr;
    return PLF_OK;
}
plf_status define_setting(pfs_settings* s,const pfs_definition* input) noexcept {
    return guarded(s,[&]() -> plf_status {
        if(!input||input->struct_size!=sizeof(*input)||input->reserved ||
           !key_valid(input->name,PFS_MAX_NAME_BYTES) ||
           !value_valid(input->default_value)||
           !value_valid(input->minimum)||!value_valid(input->maximum)||
           input->default_value.kind!=input->minimum.kind||
           input->default_value.kind!=input->maximum.kind)
            return PLF_INVALID_ARGUMENT;
        if(s->count>=PFS_MAX_DEFINITIONS) return PLF_QUEUE_FULL;
        if(find(s,input->name)) return PLF_ALREADY_EXISTS;
        pfs_settings::definition d{};
        d.size=input->name.size;
        std::memcpy(d.name,input->name.data,d.size);
        d.fallback=input->default_value;
        d.minimum=input->minimum;
        d.maximum=input->maximum;
        d.required=input->required_capabilities;
        if(!constrained(d,d.fallback)) return PLF_INVALID_ARGUMENT;
        s->definitions[s->count++]=d;
        return PLF_OK;
    });
}
plf_status write(pfs_settings* s,pfs_scope scope,plf_string_view profile,
                 plf_string_view name,const pfi_value* value,uint64_t expected,bool erase) noexcept {
    return guarded(s,[&]() -> plf_status {
        const auto* def=key_valid(name,PFS_MAX_NAME_BYTES)?find(s,name):nullptr;
        if(!def) return PLF_NOT_FOUND;
        if(def->required) return PLF_INVALID_STATE; /* guarded setter required */
        if(!erase && (!value||!constrained(*def,*value))) return PLF_INVALID_ARGUMENT;
        char key[PFI_MAX_KEY_BYTES+1]{};
        plf_string_view full{};
        if(!storage_key(scope,profile,name,key,&full)) return PLF_INVALID_ARGUMENT;
        pfi_patch patch{};
        patch.struct_size=sizeof(patch);
        patch.key=full;
        patch.erase=erase?1u:0u;
        patch.expected_revision=expected;
        if(!erase) patch.value=*value;
        return s->information->apply(s->store,&patch,1,nullptr);
    });
}
plf_status set(pfs_settings* s,pfs_scope scope,plf_string_view profile,
               plf_string_view name,const pfi_value* value,uint64_t expected) noexcept {
    return write(s,scope,profile,name,value,expected,false);
}
plf_status erase(pfs_settings* s,pfs_scope scope,plf_string_view profile,
                 plf_string_view name,uint64_t expected) noexcept {
    return write(s,scope,profile,name,nullptr,expected,true);
}
plf_status resolve(pfs_settings* s,const pfs_profile* profile,
                   plf_string_view name,pfs_resolution* out) noexcept {
    return guarded(s,[&]() -> plf_status {
        if(!profile||profile->struct_size!=sizeof(*profile)||profile->reserved ||
           !out||out->struct_size!=sizeof(*out)||!key_valid(name,PFS_MAX_NAME_BYTES))
            return PLF_INVALID_ARGUMENT;
        const auto* d=find(s,name);
        if(!d) return PLF_NOT_FOUND;
        if((profile->effective_capabilities&d->required)!=d->required)
            return PLF_INVALID_STATE;
        const plf_string_view ids[4]{
            profile->activity,profile->application,profile->device,{"global",6}
        };
        const pfs_scope scopes[4]{
            PFS_ACTIVITY,PFS_APPLICATION,PFS_DEVICE,PFS_GLOBAL
        };
        for(size_t i=0;i<4;++i) {
            if(scopes[i]!=PFS_GLOBAL && !ids[i].size) continue;
            char key[PFI_MAX_KEY_BYTES+1]{};
            plf_string_view full{};
            if(!storage_key(scopes[i],ids[i],name,key,&full))
                return PLF_INVALID_ARGUMENT;
            pfi_entry e{};
            e.struct_size=sizeof(e);
            const auto status=s->information->get(s->store,full,&e);
            if(status==PLF_NOT_FOUND) continue;
            if(status!=PLF_OK) return status;
            *out={sizeof(*out),scopes[i],e.revision,e.value};
            return PLF_OK;
        }
        *out={sizeof(*out),PFS_DEFAULT,0,d->fallback};
        return PLF_OK;
    });
}
plf_status snapshot(pfs_settings* s,pfi_snapshot* out) noexcept {
    return guarded(s,[&]() -> plf_status {
        return s->information->snapshot(s->store,out);
    });
}
plf_status set_authorized(pfs_settings* s,pfa_application* app,
    pfs_scope scope,plf_string_view profile,plf_string_view name,
    const pfi_value* value,uint64_t expected,uint64_t* undo_token) noexcept {
    return guarded(s,[&]() -> plf_status {
        if(!undo_token||!value||!key_valid(name,PFS_MAX_NAME_BYTES))
            return PLF_INVALID_ARGUMENT;
        const auto* definition=find(s,name);
        if(!definition)return PLF_NOT_FOUND;
        if(!constrained(*definition,*value))return PLF_INVALID_ARGUMENT;
        if(definition->required){
            if(!app)return PLF_INVALID_STATE;
            const auto* api=pfa_get_api(PFA_ABI_MAJOR,PFA_ABI_MINOR);
            if(!api||api->struct_size<sizeof(pfa_api_v1))
                return PLF_INCOMPATIBLE_SERVICE;
            plp_feature_result caps{};caps.struct_size=sizeof(caps);
            const auto result=api->assess(app,definition->required,&caps);
            if(result!=PLF_OK)return result;
            if(caps.state!=PLP_FEATURE_AVAILABLE)return PLF_INVALID_STATE;
        }
        char key[PFI_MAX_KEY_BYTES+1]{};
        plf_string_view full{};
        if(!storage_key(scope,profile,name,key,&full))return PLF_INVALID_ARGUMENT;
        pfi_entry previous{};previous.struct_size=sizeof(previous);
        const auto prior=s->information->get(s->store,full,&previous);
        if(prior!=PLF_NOT_FOUND&&prior!=PLF_OK)return prior;
        if(!s->next_token)return PLF_INVALID_STATE;
        pfi_patch patch{};
        patch.struct_size=sizeof(patch);
        patch.key=full;
        patch.value=*value;
        patch.expected_revision=expected;
        uint64_t committed=0;
        const auto status=s->information->apply(s->store,&patch,1,&committed);
        if(status!=PLF_OK)return status;
        const uint64_t token=s->next_token++;
        auto& record=s->history[static_cast<size_t>(token%32)];
        record={};
        record.token=token;
        record.revision=committed;
        record.required=definition->required;
        record.key_length=full.size;
        std::memcpy(record.key,full.data,full.size);
        record.existed=prior==PLF_OK;
        if(record.existed)record.previous=previous.value;
        *undo_token=token;
        return PLF_OK;
    });
}
plf_status undo(pfs_settings* s,pfa_application* app,uint64_t token) noexcept {
    return guarded(s,[&]() -> plf_status {
        if(!token)return PLF_INVALID_ARGUMENT;
        auto& record=s->history[static_cast<size_t>(token%32)];
        if(record.token!=token)return PLF_NOT_FOUND;
        if(record.required){
            if(!app)return PLF_INVALID_STATE;
            const auto* api=pfa_get_api(PFA_ABI_MAJOR,PFA_ABI_MINOR);
            if(!api||api->struct_size<sizeof(pfa_api_v1))
                return PLF_INCOMPATIBLE_SERVICE;
            plp_feature_result caps{};caps.struct_size=sizeof(caps);
            const auto status=api->assess(app,record.required,&caps);
            if(status!=PLF_OK)return status;
            if(caps.state!=PLP_FEATURE_AVAILABLE)return PLF_INVALID_STATE;
        }
        const plf_string_view key{record.key,record.key_length};
        pfi_patch patch{};
        patch.struct_size=sizeof(patch);
        patch.key=key;
        patch.erase=record.existed?0u:1u;
        patch.value=record.previous;
        patch.expected_revision=record.revision;
        const auto status=s->information->apply(s->store,&patch,1,nullptr);
        if(status==PLF_OK)record={};
        return status;
    });
}
plf_status preview(pfs_settings* s,const pfs_profile* profile,plf_string_view name,
                   const pfi_value* candidate,pfs_resolution* out) noexcept {
    return guarded(s,[&]() -> plf_status {
        if(!profile||profile->struct_size!=sizeof(*profile)||profile->reserved||
           !out||out->struct_size!=sizeof(*out)||!candidate||
           !key_valid(name,PFS_MAX_NAME_BYTES))return PLF_INVALID_ARGUMENT;
        const auto* definition=find(s,name);
        if(!definition)return PLF_NOT_FOUND;
        if((profile->effective_capabilities&definition->required)!=definition->required)
            return PLF_INVALID_STATE;
        if(!constrained(*definition,*candidate))return PLF_INVALID_ARGUMENT;
        *out={sizeof(*out),PFS_DEFAULT,0,*candidate};
        return PLF_OK;
    });
}
plf_status dependency_register(pfs_settings* s,const pfs_dependency* d) noexcept {
    return guarded(s,[&]() -> plf_status {
        if(!d||d->struct_size!=sizeof(*d)||d->reserved||
           !key_valid(d->setting,PFS_MAX_NAME_BYTES)||
           !key_valid(d->requires_setting,PFS_MAX_NAME_BYTES)||
           !value_valid(d->required_value))return PLF_INVALID_ARGUMENT;
        const auto* src=find(s,d->setting);
        const auto* dst=find(s,d->requires_setting);
        if(!src||!dst)return PLF_NOT_FOUND;
        const uint32_t from=static_cast<uint32_t>(src-s->definitions.data());
        const uint32_t to=static_cast<uint32_t>(dst-s->definitions.data());
        if(from==to||d->required_value.kind!=dst->fallback.kind)
           return PLF_INVALID_ARGUMENT;
        for(uint32_t i=0;i<s->dependency_count;++i)
          if(s->dependencies[i].source==from &&
             s->dependencies[i].target==to)return PLF_ALREADY_EXISTS;
        if(s->dependency_count>=s->dependencies.size())return PLF_QUEUE_FULL;
        /* Reject a cycle by reachability from target back to source. */
        std::array<bool,PFS_MAX_DEFINITIONS> visited{};
        std::array<uint32_t,PFS_MAX_DEFINITIONS> stack{};
        uint32_t depth=0;stack[depth++]=to;
        while(depth){
            const uint32_t n=stack[--depth];
            if(n==from)return PLF_INVALID_STATE;
            if(visited[n])continue;
            visited[n]=true;
            for(uint32_t i=0;i<s->dependency_count;++i)
                if(s->dependencies[i].source==n) {
                    const uint32_t next=s->dependencies[i].target;
                    if(!visited[next])stack[depth++]=next;
                }
        }
        s->dependencies[s->dependency_count++]={from,to,d->required_value};
        return PLF_OK;
    });
}
plf_status resolve_checked(pfs_settings* s,const pfs_profile* profile,
                          plf_string_view name,pfs_resolution* out) noexcept {
    if(!s)return PLF_INVALID_ARGUMENT;
    if(!profile||!out||out->struct_size!=sizeof(*out))return PLF_INVALID_ARGUMENT;
    /* No recursive gate: read existing underlying Information entries from
     * the same owner thread, reusing one deterministic local resolution. */
    return guarded(s,[&]() -> plf_status {
        const auto* def=key_valid(name,PFS_MAX_NAME_BYTES)?find(s,name):nullptr;
        if(!def)return PLF_NOT_FOUND;
        if(profile->struct_size!=sizeof(*profile)||profile->reserved||
           (profile->effective_capabilities&def->required)!=def->required)
            return PLF_INVALID_ARGUMENT;
        const uint32_t index=static_cast<uint32_t>(def-s->definitions.data());
        std::array<bool,PFS_MAX_DEFINITIONS> active{};
        std::array<bool,PFS_MAX_DEFINITIONS> completed{};
        std::array<uint32_t,PFS_MAX_DEFINITIONS> pending{};
        uint32_t depth=0;pending[depth++]=index;
        while(depth){
            const uint32_t next=pending[depth-1];
            if(!active[next])active[next]=true;
            bool descended=false;
            for(uint32_t i=0;i<s->dependency_count;++i)
               if(s->dependencies[i].source==next){
                  const uint32_t target=s->dependencies[i].target;
                  if(active[target]&&!completed[target])return PLF_INVALID_STATE;
                  if(!completed[target]){pending[depth++]=target;descended=true;break;}
               }
            if(descended)continue;
            completed[next]=true;active[next]=false;--depth;
            const auto& declared=s->definitions[next];
            const plf_string_view ids[4]{
                profile->activity,profile->application,profile->device,{"global",6}};
            const pfs_scope scopes[4]{
                PFS_ACTIVITY,PFS_APPLICATION,PFS_DEVICE,PFS_GLOBAL};
            pfs_resolution selected{};
            selected.struct_size=sizeof(selected);
            selected.scope=PFS_DEFAULT;selected.value=declared.fallback;
            if((profile->effective_capabilities&declared.required)!=declared.required)
                return PLF_INVALID_STATE;
            for(size_t j=0;j<4;++j){
                if(scopes[j]!=PFS_GLOBAL&&!ids[j].size)continue;
                char key[PFI_MAX_KEY_BYTES+1]{};
                plf_string_view full{};
                const plf_string_view n{declared.name,declared.size};
                if(!storage_key(scopes[j],ids[j],n,key,&full))return PLF_INVALID_ARGUMENT;
                pfi_entry entry{};entry.struct_size=sizeof(entry);
                const auto status=s->information->get(s->store,full,&entry);
                if(status==PLF_NOT_FOUND)continue;
                if(status!=PLF_OK)return status;
                selected={sizeof(selected),scopes[j],entry.revision,entry.value};
                break;
            }
            for(uint32_t j=0;j<s->dependency_count;++j)
              if(s->dependencies[j].target==next &&
                 !completed[s->dependencies[j].source])return PLF_INVALID_STATE;
            if(next==index)*out=selected;
        }
        /* Check each dependency's effective value without rerouting through
         * another Settings gate. Value verification is strict typed scalar. */
        for(uint32_t i=0;i<s->dependency_count;++i){
            const auto& d=s->dependencies[i];
            if(!completed[d.source])continue;
            const auto& ref=s->definitions[d.target];
            const plf_string_view ids[4]{
                profile->activity,profile->application,profile->device,{"global",6}};
            const pfs_scope scopes[4]{
                PFS_ACTIVITY,PFS_APPLICATION,PFS_DEVICE,PFS_GLOBAL};
            pfi_value val=ref.fallback;
            for(size_t j=0;j<4;++j){
                if(scopes[j]!=PFS_GLOBAL&&!ids[j].size)continue;
                char key[PFI_MAX_KEY_BYTES+1]{};
                plf_string_view full{};
                const plf_string_view name{ref.name,ref.size};
                if(!storage_key(scopes[j],ids[j],name,key,&full))
                   return PLF_INVALID_ARGUMENT;
                pfi_entry entry{};entry.struct_size=sizeof(entry);
                const auto status=s->information->get(s->store,full,&entry);
                if(status==PLF_NOT_FOUND)continue;
                if(status!=PLF_OK)return status;
                val=entry.value;break;
            }
            if(val.kind!=d.required.kind)return PLF_INCOMPATIBLE_TYPE;
            if(val.kind==PFI_BOOL&&val.data.boolean!=d.required.data.boolean)
                return PLF_INVALID_STATE;
            if(val.kind==PFI_I64&&val.data.i64!=d.required.data.i64)
                return PLF_INVALID_STATE;
            if(val.kind==PFI_F64&&val.data.f64!=d.required.data.f64)
                return PLF_INVALID_STATE;
        }
        return PLF_OK;
    });
}
const pfs_api_v1 table{
    sizeof(pfs_api_v1),PFS_ABI_MAJOR,PFS_ABI_MINOR,
    create,destroy,define_setting,set,erase,resolve,snapshot,
    set_authorized,undo,preview,dependency_register,resolve_checked
};
} // namespace
extern "C" const pfs_api_v1* pfs_get_api(uint32_t major,uint32_t minor) {
    return major==PFS_ABI_MAJOR&&minor<=PFS_ABI_MINOR?&table:nullptr;
}
