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
        std::shared_ptr<uint8_t[]> bytes;
        size_t size=0;
        uint64_t accessed=0;
        uint32_t priority=0;
        uint32_t pins=0;
    };
    struct lease_entry { uint64_t token=0, key=0; };
    std::atomic_flag gate=ATOMIC_FLAG_INIT;
    std::atomic<uint32_t> running_jobs{0};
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
    if(e.bytes.use_count()==1)c->owned-=e.size;
    e=pfr_cache::entry{};
    --c->count;
}
bool reclaimable(const pfr_cache* c,size_t needed,int exclude,
                 bool need_slot) noexcept {
    size_t available=c->memory_budget-c->owned;
    if(exclude>=0 && c->records[static_cast<size_t>(exclude)].bytes.use_count()==1)
        available+=c->records[static_cast<size_t>(exclude)].size;
    uint32_t candidates=0;
    for(uint32_t i=0;i<c->capacity;++i) {
        const auto& e=c->records[i];
        if(!e.key || e.pins || static_cast<int>(i)==exclude) continue;
        if(e.bytes.use_count()==1)available+=e.size;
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
    if(c->live_leases || c->running_jobs.load(std::memory_order_acquire)) {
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
        if(c->clock==UINT64_MAX) {
            ++c->rejected; return PLF_INVALID_STATE;
        }
        if(previous>=0) {
            auto& prior=c->records[static_cast<size_t>(previous)];
            if(prior.size==length&&!std::memcmp(prior.bytes.get(),data,length)) {
                prior.priority=priority;prior.accessed=++c->clock;return PLF_OK;
            }
        }
        int matching=-1;
        for(uint32_t i=0;i<c->capacity;++i) {
            const auto& candidate=c->records[i];
            if(candidate.key && static_cast<int>(i)!=previous &&
               candidate.size==length &&
               !std::memcmp(candidate.bytes.get(),data,length)) {
                matching=static_cast<int>(i);break;
            }
        }
        const size_t additional=matching>=0?0:length;
        if(!reclaimable(c,additional,previous,need_slot)) {
            ++c->rejected;return PLF_QUEUE_FULL;
        }
        std::shared_ptr<uint8_t[]> payload;
        if(matching>=0)payload=c->records[static_cast<size_t>(matching)].bytes;
        else {
            auto fresh=std::unique_ptr<uint8_t[]>(new(std::nothrow)uint8_t[length]);
            if(!fresh) {++c->rejected;return PLF_OUT_OF_MEMORY;}
            std::memcpy(fresh.get(),data,length);
            payload=std::shared_ptr<uint8_t[]>(std::move(fresh));
        }
        if(previous>=0)erase_slot(c,static_cast<size_t>(previous));
        while(c->memory_budget-c->owned<additional || c->count>=c->capacity) {
            const int pos=victim(c,-1);
            if(pos<0) {++c->rejected;return PLF_INTERNAL_ERROR;}
            erase_slot(c,static_cast<size_t>(pos));++c->evictions;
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
        if(matching<0)c->owned+=length;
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
} // namespace
struct pfr_async_job {
    const plf_api_v1* api=nullptr;
    plf_context* foundation=nullptr;
    pfr_cache* cache=nullptr;
    pfr_provider provider{};
    uint64_t task_id=0;
    std::atomic<bool> finished{false};
};
namespace {
plf_status load(pfr_cache* c,const pfr_provider* p) noexcept {
    if(!c||!p||p->struct_size!=sizeof(*p)||p->reserved||
       !p->read||!p->key||!p->size_bytes||p->size_bytes>c->memory_budget||
       p->priority>3||!p->chunk_bytes||p->chunk_bytes>65536)
        return PLF_INVALID_ARGUMENT;
    try {
        auto bytes=std::unique_ptr<uint8_t[]>(
            new(std::nothrow)uint8_t[static_cast<size_t>(p->size_bytes)]);
        if(!bytes)return PLF_OUT_OF_MEMORY;
        for(uint64_t offset=0;offset<p->size_bytes;){
            const size_t count=static_cast<size_t>(
                p->size_bytes-offset<p->chunk_bytes?
                p->size_bytes-offset:p->chunk_bytes);
            const auto status=p->read(p->user,offset,bytes.get()+offset,count);
            if(status!=PLF_OK)return status;
            offset+=count;
        }
        return put(c,p->key,bytes.get(),p->size_bytes,p->priority);
    }catch(const std::bad_alloc&){return PLF_OUT_OF_MEMORY;}
     catch(...){return PLF_INTERNAL_ERROR;}
}
plf_status work(void* user) noexcept {
    auto* j=static_cast<pfr_async_job*>(user);
    const auto status=load(j->cache,&j->provider);
    j->cache->running_jobs.fetch_sub(1,std::memory_order_acq_rel);
    j->finished.store(true,std::memory_order_release);
    return status;
}
plf_status load_async(pfr_cache* cache,plf_context* foundation,
                      const pfr_provider* provider,pfr_async_job** out) noexcept {
    if(!out)return PLF_INVALID_ARGUMENT;
    *out=nullptr;
    if(!cache||!foundation||!provider||provider->struct_size!=sizeof(*provider)||
       provider->reserved||!provider->read||!provider->key||
       !provider->size_bytes||provider->priority>3||
       !provider->chunk_bytes||provider->chunk_bytes>65536)
        return PLF_INVALID_ARGUMENT;
    const auto* api=plf_get_api(PLF_ABI_MAJOR,PLF_ABI_MINOR);
    if(!api||api->struct_size<sizeof(plf_api_v1))return PLF_INCOMPATIBLE_SERVICE;
    auto* job=new(std::nothrow)pfr_async_job();
    if(!job)return PLF_OUT_OF_MEMORY;
    job->api=api;job->cache=cache;job->foundation=foundation;job->provider=*provider;
    cache->running_jobs.fetch_add(1,std::memory_order_acq_rel);
    const auto result=api->task_submit_ex(foundation,work,job,&job->task_id);
    if(result!=PLF_OK){
        cache->running_jobs.fetch_sub(1,std::memory_order_acq_rel);
        delete job;return result;
    }
    *out=job;return PLF_OK;
}
plf_status poll(pfr_async_job* job,plf_task_state* state,plf_status* result) noexcept {
    if(!job||!state||!result)return PLF_INVALID_ARGUMENT;
    const auto status=job->api->task_get(job->foundation,job->task_id,state,result);
    if(status==PLF_OK&&*state==PLF_TASK_CANCELLED &&
       !job->finished.exchange(true,std::memory_order_acq_rel))
        job->cache->running_jobs.fetch_sub(1,std::memory_order_acq_rel);
    return status;
}
plf_status job_release(pfr_async_job** out) noexcept {
    if(!out||!*out)return PLF_INVALID_ARGUMENT;
    auto* job=*out;
    plf_task_state state{};plf_status result{};
    const auto check=poll(job,&state,&result);
    if(check!=PLF_OK)return check;
    if(!job->finished.load(std::memory_order_acquire))return PLF_INVALID_STATE;
    const auto released=job->api->task_release(job->foundation,job->task_id);
    if(released!=PLF_OK)return released;
    delete job;*out=nullptr;return PLF_OK;
}
} // namespace
plf_status upload_texture(pfr_cache* cache,pxc_runtime* composer,
    uint64_t key,uint64_t texture_id,uint32_t width,uint32_t height,uint32_t stride) noexcept {
    if(!cache||!composer||!key||!texture_id||!width||!height||
       width>4096||height>4096||stride<width*4u)return PLF_INVALID_ARGUMENT;
    if(static_cast<uint64_t>(stride)>UINT64_MAX/height)return PLF_INVALID_ARGUMENT;
    const auto* api=pxc_get_api(PXC_ABI_MAJOR,PXC_ABI_MINOR);
    if(!api||api->struct_size<sizeof(pxc_api_v1))return PLF_INCOMPATIBLE_SERVICE;
    pfr_resource_view data{};data.struct_size=sizeof(data);
    const auto acquired=acquire(cache,key,&data);
    if(acquired!=PLF_OK)return acquired;
    plf_status status=PLF_INVALID_ARGUMENT;
    if(data.size_bytes>=static_cast<uint64_t>(stride)*height) {
        const pxc_texture image{sizeof(pxc_texture),width,height,stride,
                                texture_id,data.data};
        status=api->texture_set(composer,&image);
    }
    const auto released=release(cache,data.lease);
    return status!=PLF_OK?status:released;
}
plf_status upload_font(pfr_cache* cache,pxc_runtime* composer,
    uint64_t key,const pxc_bitmap_font* metadata) noexcept {
    if(!cache||!composer||!key||!metadata||
       metadata->struct_size!=sizeof(*metadata)||metadata->reserved||
       !metadata->glyph_count||!metadata->columns||!metadata->glyph_height||
       !metadata->glyph_width)return PLF_INVALID_ARGUMENT;
    const auto* api=pxc_get_api(PXC_ABI_MAJOR,PXC_ABI_MINOR);
    if(!api||api->struct_size<sizeof(pxc_api_v1))return PLF_INCOMPATIBLE_SERVICE;
    const uint64_t rows=(static_cast<uint64_t>(metadata->glyph_count)+
                         metadata->columns-1)/metadata->columns;
    if(rows && metadata->stride_bytes>UINT64_MAX/rows/metadata->glyph_height)
        return PLF_INVALID_ARGUMENT;
    const uint64_t needed=rows*metadata->glyph_height*metadata->stride_bytes;
    pfr_resource_view data{};data.struct_size=sizeof(data);
    const auto acquired=acquire(cache,key,&data);
    if(acquired!=PLF_OK)return acquired;
    plf_status status=PLF_INVALID_ARGUMENT;
    if(data.size_bytes>=needed) {
        pxc_bitmap_font font=*metadata;
        font.alpha8=data.data;
        status=api->font_set(composer,&font);
    }
    const auto released=release(cache,data.lease);
    return status!=PLF_OK?status:released;
}
const pfr_api_v1 api{
    sizeof(pfr_api_v1),PFR_ABI_MAJOR,PFR_ABI_MINOR,
    create_cache,destroy_cache,put,acquire,release,remove,trim,set_budget,stats,
    load,load_async,poll,job_release,upload_texture,upload_font
};
} // namespace
extern "C" const pfr_api_v1* pfr_get_api(uint32_t major,uint32_t minor) {
    return major==PFR_ABI_MAJOR && minor<=PFR_ABI_MINOR ? &api : nullptr;
}
