#include "framework/resource/abi/postlain_resource.h"
#include <array>
#include <atomic>
#include <cstring>
#include <limits>
#include <memory>
#include <new>
#include <utility>

struct pfr_cache {
    struct entry {
        uint64_t key=0;
        std::unique_ptr<uint8_t[]> bytes;
        size_t size=0;
        uint64_t accessed=0;
        uint32_t priority=0;
        uint32_t pins=0;
    };
    struct lease_entry { uint64_t token=0, key=0; };
    std::atomic_flag gate=ATOMIC_FLAG_INIT;
    std::unique_ptr<entry[]> records;
    std::array<lease_entry,PFR_MAX_LEASES> leases{};
    size_t memory_budget=0, owned=0;
    uint32_t capacity=0, count=0, live_leases=0;
    uint64_t clock=0, next_lease=1;
    uint64_t hits=0, misses=0, evictions=0, rejected=0;
};

namespace {
template<typename F>
plf_status guarded(pfr_cache* c,F&& f) noexcept {
    if(!c) return PLF_INVALID_ARGUMENT;
    if(c->gate.test_and_set(std::memory_order_acquire)) return PLF_INVALID_STATE;
    plf_status out=PLF_INTERNAL_ERROR;
    try { out=std::forward<F>(f)(); }
    catch(const std::bad_alloc&) { out=PLF_OUT_OF_MEMORY; }
    catch(...) { out=PLF_INTERNAL_ERROR; }
    c->gate.clear(std::memory_order_release);
    return out;
}
int find(const pfr_cache* c,uint64_t key) noexcept {
    for(uint32_t i=0;i<c->capacity;++i)
        if(c->records[i].key==key) return static_cast<int>(i);
    return -1;
}
int free_slot(const pfr_cache* c) noexcept {
    for(uint32_t i=0;i<c->capacity;++i)
        if(!c->records[i].key) return static_cast<int>(i);
    return -1;
}
int victim(const pfr_cache* c,int excluded) noexcept {
    int result=-1;
    for(uint32_t i=0;i<c->capacity;++i) {
        const auto& e=c->records[i];
        if(!e.key || e.pins || static_cast<int>(i)==excluded) continue;
        if(result<0) { result=static_cast<int>(i); continue; }
        const auto& old=c->records[static_cast<size_t>(result)];
        if(e.priority<old.priority ||
           (e.priority==old.priority && e.accessed<old.accessed))
            result=static_cast<int>(i);
    }
    return result;
}
void erase_slot(pfr_cache* c,size_t index) noexcept {
    auto& e=c->records[index];
    c->owned-=e.size;
    e=pfr_cache::entry{};
    --c->count;
}
bool reclaimable(const pfr_cache* c,size_t needed,int exclude,
                 bool need_slot) noexcept {
    size_t available=c->memory_budget-c->owned;
    if(exclude>=0) available+=c->records[static_cast<size_t>(exclude)].size;
    uint32_t candidates=0;
    for(uint32_t i=0;i<c->capacity;++i) {
        const auto& e=c->records[i];
        if(!e.key || e.pins || static_cast<int>(i)==exclude) continue;
        available+=e.size;
        ++candidates;
    }
    return available>=needed && (!need_slot || c->count<c->capacity || candidates>0);
}
plf_status create_cache(uint32_t n,uint64_t budget,pfr_cache** out) noexcept {
    if(!out) return PLF_INVALID_ARGUMENT;
    *out=nullptr;
    if(!n || n>PFR_MAX_RESOURCES || !budget ||
       budget>static_cast<uint64_t>(std::numeric_limits<size_t>::max()))
        return PLF_INVALID_ARGUMENT;
    try {
        auto c=std::make_unique<pfr_cache>();
        c->records=std::make_unique<pfr_cache::entry[]>(n);
        c->capacity=n;
        c->memory_budget=static_cast<size_t>(budget);
        *out=c.release();
        return PLF_OK;
    } catch(const std::bad_alloc&) { return PLF_OUT_OF_MEMORY; }
    catch(...) { return PLF_INTERNAL_ERROR; }
}
plf_status destroy_cache(pfr_cache** handle) noexcept {
    if(!handle||!*handle) return PLF_INVALID_ARGUMENT;
    auto* c=*handle;
    if(c->gate.test_and_set(std::memory_order_acquire)) return PLF_INVALID_STATE;
    if(c->live_leases) {
        c->gate.clear(std::memory_order_release);
        return PLF_INVALID_STATE;
    }
    delete c;
    *handle=nullptr;
    return PLF_OK;
}
plf_status put(pfr_cache* c,uint64_t key,const void* data,uint64_t bytes,
               uint32_t priority) noexcept {
    return guarded(c,[&]() -> plf_status {
        if(!key||!data||!bytes||priority>3||bytes>c->memory_budget) {
            ++c->rejected; return PLF_INVALID_ARGUMENT;
        }
        const int previous=find(c,key);
        if(previous>=0 && c->records[static_cast<size_t>(previous)].pins) {
            ++c->rejected; return PLF_INVALID_STATE;
        }
        const size_t length=static_cast<size_t>(bytes);
        const bool need_slot=previous<0 && c->count==c->capacity;
        if(!reclaimable(c,length,previous,need_slot)) {
            ++c->rejected; return PLF_QUEUE_FULL;
        }
        if(c->clock==UINT64_MAX) {
            ++c->rejected; return PLF_INVALID_STATE;
        }
        /* Allocate + copy before any eviction, preserving old data on OOM. */
        auto payload=std::unique_ptr<uint8_t[]>(new(std::nothrow) uint8_t[length]);
        if(!payload) { ++c->rejected; return PLF_OUT_OF_MEMORY; }
        std::memcpy(payload.get(),data,length);
        if(previous>=0) erase_slot(c,static_cast<size_t>(previous));
        while(c->memory_budget-c->owned<length ||
              c->count>=c->capacity) {
            const int pos=victim(c,-1);
            if(pos<0) { ++c->rejected; return PLF_INTERNAL_ERROR; }
            erase_slot(c,static_cast<size_t>(pos));
            ++c->evictions;
        }
        const int pos=free_slot(c);
        if(pos<0) return PLF_INTERNAL_ERROR;
        auto& entry=c->records[static_cast<size_t>(pos)];
        entry.key=key;
        entry.bytes=std::move(payload);
        entry.size=length;
        entry.priority=priority;
        entry.accessed=++c->clock;
        ++c->count;
        c->owned+=length;
        return PLF_OK;
    });
}
plf_status acquire(pfr_cache* c,uint64_t key,pfr_resource_view* out) noexcept {
    return guarded(c,[&]() -> plf_status {
        if(!key||!out||out->struct_size!=sizeof(*out)) {
            ++c->rejected; return PLF_INVALID_ARGUMENT;
        }
        const int pos=find(c,key);
        if(pos<0) { ++c->misses; return PLF_NOT_FOUND; }
        if(!c->next_lease || c->clock==UINT64_MAX) {
            ++c->rejected; return PLF_INVALID_STATE;
        }
        for(auto& lease:c->leases) if(!lease.token) {
            auto& entry=c->records[static_cast<size_t>(pos)];
            const uint64_t token=c->next_lease++;
            lease={token,key};
            ++entry.pins;
            ++c->live_leases;
            entry.accessed=++c->clock;
            ++c->hits;
            *out={sizeof(*out),entry.priority,key,token,entry.bytes.get(),entry.size};
            return PLF_OK;
        }
        ++c->rejected;
        return PLF_QUEUE_FULL;
    });
}
plf_status release(pfr_cache* c,uint64_t token) noexcept {
    return guarded(c,[&]() -> plf_status {
        if(!token) { ++c->rejected; return PLF_INVALID_ARGUMENT; }
        for(auto& lease:c->leases) if(lease.token==token) {
            const int pos=find(c,lease.key);
            if(pos<0 || !c->records[static_cast<size_t>(pos)].pins)
                return PLF_INTERNAL_ERROR;
            --c->records[static_cast<size_t>(pos)].pins;
            --c->live_leases;
            lease={};
            return PLF_OK;
        }
        ++c->rejected;
        return PLF_NOT_FOUND;
    });
}
plf_status remove(pfr_cache* c,uint64_t key) noexcept {
    return guarded(c,[&]() -> plf_status {
        if(!key) return PLF_INVALID_ARGUMENT;
        const int pos=find(c,key);
        if(pos<0) return PLF_NOT_FOUND;
        if(c->records[static_cast<size_t>(pos)].pins) return PLF_INVALID_STATE;
        erase_slot(c,static_cast<size_t>(pos));
        return PLF_OK;
    });
}
plf_status trim(pfr_cache* c,uint64_t target,uint64_t* reclaimed) noexcept {
    return guarded(c,[&]() -> plf_status {
        if(target>c->memory_budget) return PLF_INVALID_ARGUMENT;
        size_t pinned=0;
        for(uint32_t i=0;i<c->capacity;++i) {
            const auto& e=c->records[i];
            if(e.key&&e.pins) pinned+=e.size;
        }
        if(pinned>target) return PLF_INVALID_STATE; /* no partial trim */
        const size_t before=c->owned;
        while(c->owned>target) {
            const int pos=victim(c,-1);
            if(pos<0) return PLF_INTERNAL_ERROR;
            erase_slot(c,static_cast<size_t>(pos));
            ++c->evictions;
        }
        if(reclaimed) *reclaimed=before-c->owned;
        return PLF_OK;
    });
}
plf_status set_budget(pfr_cache* c,uint64_t new_budget) noexcept {
    return guarded(c,[&]() -> plf_status {
        if(!new_budget || new_budget>std::numeric_limits<size_t>::max())
            return PLF_INVALID_ARGUMENT;
        size_t pinned=0;
        for(uint32_t i=0;i<c->capacity;++i)
            if(c->records[i].key && c->records[i].pins)
                pinned+=c->records[i].size;
        if(pinned>new_budget) return PLF_INVALID_STATE;
        while(c->owned>new_budget) {
            const int pos=victim(c,-1);
            if(pos<0) return PLF_INTERNAL_ERROR;
            erase_slot(c,static_cast<size_t>(pos));
            ++c->evictions;
        }
        c->memory_budget=static_cast<size_t>(new_budget);
        return PLF_OK;
    });
}
plf_status stats(pfr_cache* c,pfr_cache_stats* out) noexcept {
    return guarded(c,[&]() -> plf_status {
        if(!out||out->struct_size!=sizeof(*out)) return PLF_INVALID_ARGUMENT;
        *out={sizeof(*out),c->capacity,c->count,c->live_leases,
              c->memory_budget,c->owned,c->hits,c->misses,c->evictions,c->rejected};
        return PLF_OK;
    });
}
const pfr_api_v1 api{
    sizeof(pfr_api_v1),PFR_ABI_MAJOR,PFR_ABI_MINOR,
    create_cache,destroy_cache,put,acquire,release,remove,trim,set_budget,stats
};
} // namespace
extern "C" const pfr_api_v1* pfr_get_api(uint32_t major,uint32_t minor) {
    return major==PFR_ABI_MAJOR && minor<=PFR_ABI_MINOR ? &api : nullptr;
}
