#include "framework/information/abi/postlain_information.h"
#include <array>
#include <atomic>
#include <cmath>
#include <cstring>
#include <memory>
#include <new>
#include <string_view>
#include <utility>

struct pfi_store {
    struct record {
        bool used=false;
        char key[PFI_MAX_KEY_BYTES+1]{};
        uint32_t length=0;
        uint64_t revision=0;
        pfi_value value{};
    };
    struct listener {
        uint64_t id=0;
        pfi_change_handler callback=nullptr;
        void* user=nullptr;
    };
    std::atomic_flag gate=ATOMIC_FLAG_INIT;
    std::unique_ptr<record[]> records;
    std::array<listener,PFI_MAX_SUBSCRIPTIONS> listeners{};
    uint32_t capacity=0, used=0, subscription_count=0;
    uint64_t revision=0, next_listener=1, committed=0, rejected=0;
};

namespace {
template<typename F>
plf_status guarded(pfi_store* s,F&& f) noexcept {
    if(!s) return PLF_INVALID_ARGUMENT;
    if(s->gate.test_and_set(std::memory_order_acquire)) return PLF_INVALID_STATE;
    plf_status result=PLF_INTERNAL_ERROR;
    try { result=std::forward<F>(f)(); }
    catch(const std::bad_alloc&) { result=PLF_OUT_OF_MEMORY; }
    catch(...) { result=PLF_INTERNAL_ERROR; }
    s->gate.clear(std::memory_order_release);
    return result;
}
bool valid_key(plf_string_view v) noexcept {
    if(!v.data || !v.size || v.size>PFI_MAX_KEY_BYTES) return false;
    for(size_t i=0;i<v.size;++i) {
        unsigned char c=static_cast<unsigned char>(v.data[i]);
        if(!((c>='a'&&c<='z')||(c>='A'&&c<='Z')||
             (c>='0'&&c<='9')||c=='.'||c=='_'||c=='-'||c=='/')) return false;
    }
    return true;
}
bool valid_value(const pfi_value& v) noexcept {
    if(v.struct_size!=sizeof(pfi_value)) return false;
    if(v.kind==PFI_BOOL) return v.data.boolean<=1;
    if(v.kind==PFI_I64) return true;
    if(v.kind==PFI_F64) return std::isfinite(v.data.f64);
    return false;
}
int find(const pfi_store* s,plf_string_view key) noexcept {
    for(uint32_t i=0;i<s->capacity;++i) {
        const auto& e=s->records[i];
        if(e.used && e.length==key.size && !std::memcmp(e.key,key.data,key.size))
            return static_cast<int>(i);
    }
    return -1;
}
plf_status create_store(uint32_t capacity,pfi_store** out) noexcept {
    if(!out) return PLF_INVALID_ARGUMENT;
    *out=nullptr;
    if(!capacity || capacity>PFI_MAX_ENTRIES) return PLF_INVALID_ARGUMENT;
    try {
        auto s=std::make_unique<pfi_store>();
        s->records=std::make_unique<pfi_store::record[]>(capacity);
        s->capacity=capacity;
        *out=s.release();
        return PLF_OK;
    } catch(const std::bad_alloc&) { return PLF_OUT_OF_MEMORY; }
    catch(...) { return PLF_INTERNAL_ERROR; }
}
plf_status destroy_store(pfi_store** handle) noexcept {
    if(!handle || !*handle) return PLF_INVALID_ARGUMENT;
    auto* s=*handle;
    if(s->gate.test_and_set(std::memory_order_acquire)) return PLF_INVALID_STATE;
    delete s;
    *handle=nullptr;
    return PLF_OK;
}
plf_status get(pfi_store* s,plf_string_view key,pfi_entry* out) noexcept {
    return guarded(s,[&]() -> plf_status {
        if(!valid_key(key)||!out||out->struct_size!=sizeof(*out)) return PLF_INVALID_ARGUMENT;
        const int pos=find(s,key);
        if(pos<0) return PLF_NOT_FOUND;
        const auto& e=s->records[static_cast<size_t>(pos)];
        pfi_entry v{};
        v.struct_size=sizeof(v);
        v.key=key; /* stable caller-provided key, no exposure of store memory */
        v.revision=e.revision;
        v.value=e.value;
        *out=v;
        return PLF_OK;
    });
}
plf_status apply(pfi_store* s,const pfi_patch* patches,uint32_t count,
                 uint64_t* committed_revision) noexcept {
    return guarded(s,[&]() -> plf_status {
        if(!patches||!count||count>PFI_MAX_PATCHES) return PLF_INVALID_ARGUMENT;
        std::array<int,PFI_MAX_PATCHES> positions{};
        uint32_t new_count=0, erase_count=0;
        for(uint32_t i=0;i<count;++i) {
            const auto& p=patches[i];
            if(p.struct_size!=sizeof(p)||p.erase>1||!valid_key(p.key)||
               (!p.erase&&!valid_value(p.value))) { ++s->rejected; return PLF_INVALID_ARGUMENT; }
            for(uint32_t j=0;j<i;++j) {
                const auto& q=patches[j];
                if(p.key.size==q.key.size &&
                   !std::memcmp(p.key.data,q.key.data,p.key.size)) {
                    ++s->rejected; return PLF_INVALID_ARGUMENT;
                }
            }
            const int pos=find(s,p.key);
            positions[i]=pos;
            const uint64_t revision=pos<0?0:s->records[static_cast<size_t>(pos)].revision;
            if(p.expected_revision!=UINT64_MAX&&p.expected_revision!=revision) {
                ++s->rejected; return PLF_INVALID_STATE;
            }
            if(p.erase) {
                if(pos<0) { ++s->rejected; return PLF_NOT_FOUND; }
                ++erase_count;
            } else if(pos<0) ++new_count;
        }
        if(s->used-erase_count+new_count>s->capacity) {
            ++s->rejected; return PLF_QUEUE_FULL;
        }
        if(s->revision==UINT64_MAX) { ++s->rejected; return PLF_INVALID_STATE; }
        /* All patches validated before any mutation. Reuse slots erased in this batch. */
        const uint64_t revision=++s->revision;
        for(uint32_t i=0;i<count;++i) {
            if(!patches[i].erase) continue;
            auto& e=s->records[static_cast<size_t>(positions[i])];
            e=pfi_store::record{};
            --s->used;
        }
        for(uint32_t i=0;i<count;++i) {
            const auto& p=patches[i];
            if(p.erase) continue;
            int pos=positions[i];
            if(pos<0) {
                for(uint32_t j=0;j<s->capacity;++j)
                    if(!s->records[j].used) { pos=static_cast<int>(j); break; }
                if(pos<0) return PLF_INTERNAL_ERROR; /* preflight capacity guarantees a free slot */
                ++s->used;
            }
            auto& e=s->records[static_cast<size_t>(pos)];
            e.used=true;
            e.length=static_cast<uint32_t>(p.key.size);
            std::memcpy(e.key,p.key.data,p.key.size);
            e.key[p.key.size]=0;
            e.value=p.value;
            e.revision=revision;
        }
        ++s->committed;
        if(committed_revision) *committed_revision=revision;
        /* Callbacks cannot reenter the same store. Caller keeps users alive.
         * All changes are already atomically visible to later owner calls. */
        for(uint32_t i=0;i<count;++i)
            for(const auto& listener:s->listeners)
                if(listener.id&&listener.callback)
                    try { listener.callback(listener.user,revision,patches[i].key,patches[i].erase); }
                    catch(...) { /* Observer failure cannot undo a committed transaction. */ }
        return PLF_OK;
    });
}
plf_status subscribe(pfi_store* s,pfi_change_handler cb,void* user,uint64_t* token) noexcept {
    return guarded(s,[&]() -> plf_status {
        if(!cb||!token) return PLF_INVALID_ARGUMENT;
        if(s->subscription_count>=PFI_MAX_SUBSCRIPTIONS) return PLF_QUEUE_FULL;
        if(!s->next_listener) return PLF_INVALID_STATE;
        for(auto& listener:s->listeners) if(!listener.id) {
            listener={s->next_listener++,cb,user};
            ++s->subscription_count;
            *token=listener.id;
            return PLF_OK;
        }
        return PLF_INTERNAL_ERROR;
    });
}
plf_status unsubscribe(pfi_store* s,uint64_t token) noexcept {
    return guarded(s,[&]() -> plf_status {
        if(!token) return PLF_INVALID_ARGUMENT;
        for(auto& listener:s->listeners) if(listener.id==token) {
            listener={};
            --s->subscription_count;
            return PLF_OK;
        }
        return PLF_NOT_FOUND;
    });
}
plf_status enumerate(pfi_store* s,pfi_entry_visitor visit,void* user) noexcept {
    return guarded(s,[&]() -> plf_status {
        if(!visit) return PLF_INVALID_ARGUMENT;
        for(uint32_t i=0;i<s->capacity;++i) {
            const auto& e=s->records[i];
            if(!e.used) continue;
            pfi_entry entry{};
            entry.struct_size=sizeof(entry);
            entry.key={e.key,e.length};
            entry.revision=e.revision;
            entry.value=e.value;
            plf_status status=PLF_INTERNAL_ERROR;
            try { status=visit(user,&entry); }
            catch(...) { return PLF_INTERNAL_ERROR; }
            if(status!=PLF_OK) return status;
        }
        return PLF_OK;
    });
}
plf_status snapshot(pfi_store* s,pfi_snapshot* out) noexcept {
    return guarded(s,[&]() -> plf_status {
        if(!out||out->struct_size!=sizeof(*out)) return PLF_INVALID_ARGUMENT;
        *out={sizeof(*out),s->capacity,s->used,s->subscription_count,
              s->revision,s->committed,s->rejected};
        return PLF_OK;
    });
}
void wr32(uint8_t*& p,uint32_t v) noexcept {
    for(unsigned i=0;i<4;++i){*p++=static_cast<uint8_t>(v);v>>=8;}
}
void wr64(uint8_t*& p,uint64_t v) noexcept {
    for(unsigned i=0;i<8;++i){*p++=static_cast<uint8_t>(v);v>>=8;}
}
bool rd32(const uint8_t*& p,const uint8_t* end,uint32_t& v) noexcept {
    if(static_cast<size_t>(end-p)<4)return false;
    v=0;for(unsigned i=0;i<4;++i)v|=uint32_t(*p++)<<(8*i);
    return true;
}
bool rd64(const uint8_t*& p,const uint8_t* end,uint64_t& v) noexcept {
    if(static_cast<size_t>(end-p)<8)return false;
    v=0;for(unsigned i=0;i<8;++i)v|=uint64_t(*p++)<<(8*i);
    return true;
}
uint32_t digest(const uint8_t* p,size_t n) noexcept {
    uint32_t h=2166136261u;
    for(size_t i=0;i<n;++i){h^=p[i];h*=16777619u;}
    return h;
}
plf_status export_snapshot(pfi_store* s,uint8_t* dst,size_t capacity,size_t* required) noexcept {
    return guarded(s,[&]() -> plf_status {
        if(!required)return PLF_INVALID_ARGUMENT;
        size_t size=28;
        for(uint32_t i=0;i<s->capacity;++i)if(s->records[i].used)
            size+=24+s->records[i].length;
        *required=size;
        if(capacity<size)return PLF_BUFFER_TOO_SMALL;
        if(!dst)return PLF_INVALID_ARGUMENT;
        uint8_t* ptr=dst;
        wr32(ptr,0x31494650u);wr32(ptr,1);
        wr32(ptr,s->capacity);wr32(ptr,s->used);
        wr64(ptr,s->revision);
        auto* crc=ptr;wr32(ptr,0);
        for(uint32_t i=0;i<s->capacity;++i){
            const auto& e=s->records[i];
            if(!e.used)continue;
            wr32(ptr,e.length);
            wr32(ptr,e.value.kind);
            wr64(ptr,e.revision);
            uint64_t bits=0;
            if(e.value.kind==PFI_BOOL)bits=e.value.data.boolean;
            else if(e.value.kind==PFI_I64)std::memcpy(&bits,&e.value.data.i64,8);
            else std::memcpy(&bits,&e.value.data.f64,8);
            wr64(ptr,bits);
            std::memcpy(ptr,e.key,e.length);ptr+=e.length;
        }
        const uint32_t hash=digest(crc+4,static_cast<size_t>(ptr-crc-4));
        for(unsigned i=0;i<4;++i)crc[i]=static_cast<uint8_t>(hash>>(8*i));
        return PLF_OK;
    });
}
plf_status import_snapshot(pfi_store* s,const uint8_t* bytes,size_t size) noexcept {
    return guarded(s,[&]() -> plf_status {
        if(!bytes||size<28||size>28+PFI_MAX_ENTRIES*(24+PFI_MAX_KEY_BYTES))
            return PLF_INVALID_ARGUMENT;
        const uint8_t* ptr=bytes,*end=bytes+size;
        uint32_t magic=0,format=0,cap=0,count=0,stored_hash=0;
        uint64_t revision=0;
        if(!rd32(ptr,end,magic)||!rd32(ptr,end,format)||!rd32(ptr,end,cap)||
           !rd32(ptr,end,count)||!rd64(ptr,end,revision)||
           !rd32(ptr,end,stored_hash))return PLF_INCOMPATIBLE_SCHEMA;
        if(magic!=0x31494650u||format!=1||cap>s->capacity||
           count>s->capacity||(!count&&revision)||(count&&!revision))
            return PLF_INCOMPATIBLE_SCHEMA;
        if(digest(bytes+28,size-28)!=stored_hash)return PLF_INCOMPATIBLE_SCHEMA;
        auto next=std::unique_ptr<pfi_store::record[]>(
            new(std::nothrow)pfi_store::record[s->capacity]);
        if(!next)return PLF_OUT_OF_MEMORY;
        for(uint32_t i=0;i<count;++i){
            uint32_t len=0,kind=0;
            uint64_t rec_rev=0,bits=0;
            if(!rd32(ptr,end,len)||!rd32(ptr,end,kind)||
               !rd64(ptr,end,rec_rev)||!rd64(ptr,end,bits)||
               len==0||len>PFI_MAX_KEY_BYTES||
               static_cast<size_t>(end-ptr)<len||rec_rev==0||rec_rev>revision)
                return PLF_INCOMPATIBLE_SCHEMA;
            plf_string_view key{reinterpret_cast<const char*>(ptr),len};
            if(!valid_key(key))return PLF_INCOMPATIBLE_SCHEMA;
            for(uint32_t j=0;j<i;++j)
                if(next[j].length==len&&!std::memcmp(next[j].key,ptr,len))
                    return PLF_INCOMPATIBLE_SCHEMA;
            auto& e=next[i];
            e.used=true;e.length=len;e.revision=rec_rev;
            std::memcpy(e.key,ptr,len);ptr+=len;
            e.value.struct_size=sizeof(pfi_value);e.value.kind=kind;
            if(kind==PFI_BOOL)e.value.data.boolean=bits;
            else if(kind==PFI_I64)std::memcpy(&e.value.data.i64,&bits,8);
            else if(kind==PFI_F64)std::memcpy(&e.value.data.f64,&bits,8);
            else return PLF_INCOMPATIBLE_SCHEMA;
            if(!valid_value(e.value))return PLF_INCOMPATIBLE_SCHEMA;
        }
        if(ptr!=end)return PLF_INCOMPATIBLE_SCHEMA;
        /* Import is atomic at the owner-thread boundary; observer callbacks
         * are deliberately not replayed, caller must rebind subscriptions. */
        s->records.swap(next);
        s->used=count;s->revision=revision;
        ++s->committed;
        return PLF_OK;
    });
}
plf_status read_revision(pfi_store* s,uint64_t* out) noexcept {
    return guarded(s,[&]() -> plf_status {
        if(!out)return PLF_INVALID_ARGUMENT;
        *out=s->revision;return PLF_OK;
    });
}
const pfi_api_v1 table{
    sizeof(pfi_api_v1),PFI_ABI_MAJOR,PFI_ABI_MINOR,
    create_store,destroy_store,get,apply,subscribe,unsubscribe,enumerate,snapshot,
    export_snapshot,import_snapshot,read_revision
};
} // namespace
extern "C" const pfi_api_v1* pfi_get_api(uint32_t major,uint32_t minor) {
    return major==PFI_ABI_MAJOR&&minor<=PFI_ABI_MINOR?&table:nullptr;
}
