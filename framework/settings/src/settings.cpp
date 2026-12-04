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
const pfs_api_v1 table{
    sizeof(pfs_api_v1),PFS_ABI_MAJOR,PFS_ABI_MINOR,
    create,destroy,define_setting,set,erase,resolve,snapshot
};
} // namespace
extern "C" const pfs_api_v1* pfs_get_api(uint32_t major,uint32_t minor) {
    return major==PFS_ABI_MAJOR&&minor<=PFS_ABI_MINOR?&table:nullptr;
}
