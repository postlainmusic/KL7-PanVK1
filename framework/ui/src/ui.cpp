#include "framework/ui/abi/postlain_ui.h"
#include <array>
#include <atomic>
#include <cmath>
#include <cstring>
#include <new>
#include <utility>

struct pfu_session {
    struct item {
        uint64_t key=0,parent_key=0,node=0,epoch=0;
        uint32_t kind=0,style=0,flags=0;
        float x=0,y=0,w=0,h=0;
        char label[96]{};
        size_t length=0;
    };
    std::atomic_flag gate=ATOMIC_FLAG_INIT;
    pxc_runtime* engine=nullptr;
    const pxc_api_v1* api=nullptr;
    std::array<item,PFU_MAX_COMPONENTS> items{};
    uint32_t capacity=0,count=0;
    uint64_t epoch=0,revision=0,creations=0,updates=0,removals=0;
};
namespace {
template<typename F> plf_status guarded(pfu_session* u,F&& f) noexcept {
    if(!u) return PLF_INVALID_ARGUMENT;
    if(u->gate.test_and_set(std::memory_order_acquire)) return PLF_INVALID_STATE;
    plf_status result=PLF_INTERNAL_ERROR;
    try { result=std::forward<F>(f)(); }
    catch(const std::bad_alloc&) { result=PLF_OUT_OF_MEMORY; }
    catch(...) { result=PLF_INTERNAL_ERROR; }
    u->gate.clear(std::memory_order_release);
    return result;
}
bool valid(const pfu_element& e) noexcept {
    if(e.struct_size!=sizeof(e)||!e.key||e.key==e.parent_key ||
       e.kind<PXC_COMPONENT_BUTTON||e.kind>PXC_COMPONENT_LABEL||
       e.style_id>PXC_MAX_STYLES|| (e.flags&~31u) ||
       !std::isfinite(e.x)||!std::isfinite(e.y)||
       !std::isfinite(e.width)||!std::isfinite(e.height)||
       e.width<=0||e.height<=0||
       e.label.size>95 || (e.label.size && !e.label.data))
        return false;
    return true;
}
int locate(const pfu_session* u,uint64_t key) noexcept {
    for(uint32_t i=0;i<u->capacity;++i)
        if(u->items[i].key==key) return static_cast<int>(i);
    return -1;
}
int vacant(const pfu_session* u) noexcept {
    for(uint32_t i=0;i<u->capacity;++i)
        if(!u->items[i].key) return static_cast<int>(i);
    return -1;
}
bool equal(const pfu_session::item& old,const pfu_element& e) noexcept {
    return old.kind==e.kind&&old.parent_key==e.parent_key&&
           old.style==e.style_id&&old.flags==e.flags&&
           old.x==e.x&&old.y==e.y&&old.w==e.width&&old.h==e.height&&
           old.length==e.label.size&&
           (!e.label.size||!std::memcmp(old.label,e.label.data,e.label.size));
}
void store(pfu_session::item& rec,const pfu_element& e,uint64_t node,
           uint64_t epoch) noexcept {
    rec.key=e.key;rec.node=node;rec.parent_key=e.parent_key;
    rec.epoch=epoch;rec.kind=e.kind;rec.style=e.style_id;rec.flags=e.flags;
    rec.x=e.x;rec.y=e.y;rec.w=e.width;rec.h=e.height;
    rec.length=e.label.size;
    std::memset(rec.label,0,sizeof(rec.label));
    if(e.label.size)std::memcpy(rec.label,e.label.data,e.label.size);
}
plf_status create(pxc_runtime* engine,uint32_t cap,pfu_session** out) noexcept {
    if(!out) return PLF_INVALID_ARGUMENT;
    *out=nullptr;
    if(!engine||!cap||cap>PFU_MAX_COMPONENTS) return PLF_INVALID_ARGUMENT;
    const auto* api=pxc_get_api(PXC_ABI_MAJOR,PXC_ABI_MINOR);
    if(!api||api->struct_size<sizeof(pxc_api_v1)) return PLF_INCOMPATIBLE_SERVICE;
    auto* u=new(std::nothrow) pfu_session();
    if(!u) return PLF_OUT_OF_MEMORY;
    u->engine=engine;u->api=api;u->capacity=cap;
    *out=u;
    return PLF_OK;
}
plf_status destroy(pfu_session** ptr) noexcept {
    if(!ptr||!*ptr) return PLF_INVALID_ARGUMENT;
    auto* u=*ptr;
    if(u->gate.test_and_set(std::memory_order_acquire)) return PLF_INVALID_STATE;
    /* Engine recursively removes descendants. Treat already removed owned
     * child nodes as absent, but propagate any actual lifecycle failure. */
    for(uint32_t i=0;i<u->capacity;++i) {
        auto& item=u->items[i];
        if(!item.key) continue;
        const auto status=u->api->node_remove(u->engine,item.node);
        if(status!=PLF_OK&&status!=PLF_NOT_FOUND) {
            u->gate.clear(std::memory_order_release);
            return status;
        }
        item=pfu_session::item{};
    }
    delete u;
    *ptr=nullptr;
    return PLF_OK;
}
plf_status reconcile(pfu_session* u,const pfu_element* elements,uint32_t count) noexcept {
    return guarded(u,[&]() -> plf_status {
        if(count>u->capacity || (count&&!elements) || u->epoch==UINT64_MAX)
            return PLF_INVALID_ARGUMENT;
        /* Validate full logical snapshot and acyclic parent closure BEFORE
         * mutating the real Composition graph. Parents must be included.
         * No allocation, no app policy decisions, no graphics frame work. */
        for(uint32_t i=0;i<count;++i) {
            const auto& e=elements[i];
            if(!valid(e)) return PLF_INVALID_ARGUMENT;
            for(uint32_t j=0;j<i;++j)
                if(e.key==elements[j].key) return PLF_INVALID_ARGUMENT;
            if(!e.parent_key) continue;
            bool parent_found=false;
            for(uint32_t j=0;j<count;++j)
                if(elements[j].key==e.parent_key) { parent_found=true; break; }
            if(!parent_found) return PLF_INVALID_ARGUMENT;
        }
        uint64_t epoch=u->epoch+1;
        std::array<bool,PFU_MAX_COMPONENTS> done{};
        uint32_t completed=0;
        while(completed<count) {
            bool progressed=false;
            for(uint32_t i=0;i<count;++i) {
                if(done[i]) continue;
                const auto& e=elements[i];
                uint64_t parent=0;
                if(e.parent_key) {
                    const int parent_pos=locate(u,e.parent_key);
                    if(parent_pos<0 || u->items[static_cast<size_t>(parent_pos)].epoch!=epoch)
                        continue;
                    parent=u->items[static_cast<size_t>(parent_pos)].node;
                }
                const int pos=locate(u,e.key);
                if(pos>=0) {
                    auto& item=u->items[static_cast<size_t>(pos)];
                    if(!equal(item,e)) {
                        pxc_node current{};current.struct_size=sizeof(current);
                        auto status=u->api->node_get(u->engine,item.node,&current);
                        if(status!=PLF_OK) return status;
                        current.parent=parent;
                        current.x=e.x;current.y=e.y;
                        current.width=e.width;current.height=e.height;
                        current.style_id=e.style_id;
                        /* Component kind and accessibility are stored in the
                         * existing engine; changing kind requires a new node. */
                        if(item.kind!=e.kind) return PLF_INVALID_STATE;
                        status=u->api->node_upsert(u->engine,&current);
                        if(status!=PLF_OK) return status;
                        if(e.kind==PXC_COMPONENT_BUTTON||e.kind==PXC_COMPONENT_LABEL) {
                            status=u->api->text_set(u->engine,item.node,
                                                   e.label.data?e.label.data:"",
                                                   e.label.size);
                            if(status!=PLF_OK) return status;
                        }
                        ++u->updates;
                    }
                    store(item,e,item.node,epoch);
                }else {
                    const int empty=vacant(u);
                    if(empty<0) return PLF_QUEUE_FULL;
                    char label[96]{};
                    if(e.label.size)std::memcpy(label,e.label.data,e.label.size);
                    pxc_component c{};
                    c.struct_size=sizeof(c);
                    c.kind=e.kind;c.flags=e.flags;c.style_id=e.style_id;
                    c.parent=parent;c.x=e.x;c.y=e.y;
                    c.width=e.width;c.height=e.height;
                    c.label_utf8=label;
                    uint64_t id=0;
                    const auto status=u->api->component_create(u->engine,&c,&id);
                    if(status!=PLF_OK) return status;
                    store(u->items[static_cast<size_t>(empty)],e,id,epoch);
                    ++u->count;
                    ++u->creations;
                }
                done[i]=true;
                ++completed;
                progressed=true;
            }
            if(!progressed) return PLF_INVALID_STATE; /* parent cycle */
        }
        for(uint32_t i=0;i<u->capacity;++i) {
            auto& item=u->items[i];
            if(!item.key || item.epoch==epoch) continue;
            const auto status=u->api->node_remove(u->engine,item.node);
            if(status!=PLF_OK&&status!=PLF_NOT_FOUND) return status;
            item=pfu_session::item{};
            --u->count;
            ++u->removals;
        }
        u->epoch=epoch;
        ++u->revision;
        return PLF_OK;
    });
}
plf_status node_for_key(pfu_session* u,uint64_t key,uint64_t* out) noexcept {
    return guarded(u,[&]() -> plf_status {
        if(!key||!out) return PLF_INVALID_ARGUMENT;
        const int pos=locate(u,key);
        if(pos<0) return PLF_NOT_FOUND;
        *out=u->items[static_cast<size_t>(pos)].node;
        return PLF_OK;
    });
}
plf_status snapshot(pfu_session* u,pfu_snapshot* out) noexcept {
    return guarded(u,[&]() -> plf_status {
        if(!out||out->struct_size!=sizeof(*out)) return PLF_INVALID_ARGUMENT;
        *out={sizeof(*out),u->capacity,u->count,0,
              u->revision,u->creations,u->updates,u->removals};
        return PLF_OK;
    });
}
const pfu_api_v1 table{
    sizeof(pfu_api_v1),PFU_ABI_MAJOR,PFU_ABI_MINOR,
    create,destroy,reconcile,node_for_key,snapshot
};
} // namespace
extern "C" const pfu_api_v1* pfu_get_api(uint32_t major,uint32_t minor) {
    return major==PFU_ABI_MAJOR&&minor<=PFU_ABI_MINOR?&table:nullptr;
}
