#include "framework/navigation/abi/postlain_navigation.h"
#include <array>
#include <atomic>
#include <algorithm>
#include <cmath>
#include <cstring>
#include <new>
#include <utility>

struct pfn_navigation {
    struct route {
        uint64_t id=0, parent=0;
        char link[PFN_MAX_LINK_BYTES+1]{};
        size_t length=0;
    };
    struct frame { uint64_t route=0, focus=0; };
    std::atomic_flag gate=ATOMIC_FLAG_INIT;
    std::array<route,PFN_MAX_ROUTES> routes{};
    std::array<frame,PFN_MAX_HISTORY> history{};
    uint32_t max_routes=0,max_history=0,route_count=0,depth=0;
    uint64_t root=0,current=0,focus=0,revision=0;
};
namespace {
template<typename F> plf_status guarded(pfn_navigation* n,F&& f) noexcept {
    if(!n) return PLF_INVALID_ARGUMENT;
    if(n->gate.test_and_set(std::memory_order_acquire)) return PLF_INVALID_STATE;
    plf_status result=PLF_INTERNAL_ERROR;
    try { result=std::forward<F>(f)(); }
    catch(const std::bad_alloc&) { result=PLF_OUT_OF_MEMORY; }
    catch(...) { result=PLF_INTERNAL_ERROR; }
    n->gate.clear(std::memory_order_release);
    return result;
}
bool valid_link(plf_string_view v) noexcept {
    if(!v.data||!v.size||v.size>PFN_MAX_LINK_BYTES) return false;
    for(size_t i=0;i<v.size;++i) {
        const unsigned char c=static_cast<unsigned char>(v.data[i]);
        if(!((c>='a'&&c<='z')||(c>='A'&&c<='Z')||
             (c>='0'&&c<='9')||c=='/'||c=='_'||c=='-'||c=='.'))
            return false;
    }
    return true;
}
int route_at(const pfn_navigation* n,uint64_t id) noexcept {
    for(uint32_t i=0;i<n->route_count;++i)
        if(n->routes[i].id==id) return static_cast<int>(i);
    return -1;
}
plf_status create_nav(uint32_t routes,uint32_t history,pfn_navigation** out) noexcept {
    if(!out) return PLF_INVALID_ARGUMENT;
    *out=nullptr;
    if(!routes||routes>PFN_MAX_ROUTES||!history||history>PFN_MAX_HISTORY)
        return PLF_INVALID_ARGUMENT;
    auto* n=new(std::nothrow) pfn_navigation();
    if(!n) return PLF_OUT_OF_MEMORY;
    n->max_routes=routes;
    n->max_history=history;
    *out=n;
    return PLF_OK;
}
plf_status destroy_nav(pfn_navigation** h) noexcept {
    if(!h||!*h) return PLF_INVALID_ARGUMENT;
    auto* n=*h;
    if(n->gate.test_and_set(std::memory_order_acquire)) return PLF_INVALID_STATE;
    delete n;
    *h=nullptr;
    return PLF_OK;
}
plf_status define(pfn_navigation* n,const pfn_route* p) noexcept {
    return guarded(n,[&]() -> plf_status {
        if(!p||p->struct_size!=sizeof(*p)||p->reserved||!p->id ||
           p->parent==p->id || !valid_link(p->link))
            return PLF_INVALID_ARGUMENT;
        if(n->route_count>=n->max_routes) return PLF_QUEUE_FULL;
        if(route_at(n,p->id)>=0) return PLF_ALREADY_EXISTS;
        if(p->parent && route_at(n,p->parent)<0) return PLF_NOT_FOUND;
        for(uint32_t i=0;i<n->route_count;++i) {
            const auto& r=n->routes[i];
            if(r.length==p->link.size &&
               !std::memcmp(r.link,p->link.data,p->link.size))
                return PLF_ALREADY_EXISTS;
        }
        auto& r=n->routes[n->route_count++];
        r.id=p->id;
        r.parent=p->parent;
        r.length=p->link.size;
        std::memcpy(r.link,p->link.data,p->link.size);
        r.link[p->link.size]=0;
        return PLF_OK;
    });
}
plf_status enter_root(pfn_navigation* n,uint64_t root) noexcept {
    return guarded(n,[&]() -> plf_status {
        const int pos=route_at(n,root);
        if(pos<0) return PLF_NOT_FOUND;
        if(n->routes[static_cast<size_t>(pos)].parent) return PLF_INVALID_ARGUMENT;
        n->root=root;
        n->current=root;
        n->focus=0;
        n->depth=0;
        ++n->revision;
        return PLF_OK;
    });
}
plf_status push(pfn_navigation* n,uint64_t route) noexcept {
    return guarded(n,[&]() -> plf_status {
        if(!n->current) return PLF_INVALID_STATE;
        if(route_at(n,route)<0) return PLF_NOT_FOUND;
        if(n->depth>=n->max_history) return PLF_QUEUE_FULL;
        n->history[n->depth++]={n->current,n->focus};
        n->current=route;
        n->focus=0;
        ++n->revision;
        return PLF_OK;
    });
}
plf_status replace(pfn_navigation* n,uint64_t route) noexcept {
    return guarded(n,[&]() -> plf_status {
        if(!n->current) return PLF_INVALID_STATE;
        if(route_at(n,route)<0) return PLF_NOT_FOUND;
        n->current=route;
        n->focus=0;
        ++n->revision;
        return PLF_OK;
    });
}
plf_status back(pfn_navigation* n) noexcept {
    return guarded(n,[&]() -> plf_status {
        if(!n->current) return PLF_INVALID_STATE;
        if(!n->depth) return PLF_NOT_FOUND;
        const auto previous=n->history[--n->depth];
        n->current=previous.route;
        n->focus=previous.focus;
        ++n->revision;
        return PLF_OK;
    });
}
plf_status open_link(pfn_navigation* n,plf_string_view link) noexcept {
    return guarded(n,[&]() -> plf_status {
        if(!n->current || !valid_link(link)) return PLF_INVALID_ARGUMENT;
        for(uint32_t i=0;i<n->route_count;++i) {
            const auto& route=n->routes[i];
            if(route.length!=link.size ||
               std::memcmp(route.link,link.data,link.size)) continue;
            if(n->depth>=n->max_history) return PLF_QUEUE_FULL;
            n->history[n->depth++]={n->current,n->focus};
            n->current=route.id;
            n->focus=0;
            ++n->revision;
            return PLF_OK;
        }
        return PLF_NOT_FOUND;
    });
}
plf_status focus_set(pfn_navigation* n,uint64_t focus) noexcept {
    return guarded(n,[&]() -> plf_status {
        if(!n->current) return PLF_INVALID_STATE;
        if(n->focus!=focus) { n->focus=focus; ++n->revision; }
        return PLF_OK;
    });
}
plf_status snapshot(pfn_navigation* n,pfn_snapshot* out) noexcept {
    return guarded(n,[&]() -> plf_status {
        if(!out||out->struct_size!=sizeof(*out)) return PLF_INVALID_ARGUMENT;
        *out={sizeof(*out),n->route_count,n->depth,0,
              n->current,n->focus,n->revision};
        return PLF_OK;
    });
}
plf_status reset_to_root(pfn_navigation* n) noexcept {
    return guarded(n,[&]() -> plf_status {
        if(!n->root) return PLF_INVALID_STATE;
        n->current=n->root;
        n->focus=0;
        n->depth=0;
        ++n->revision;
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
    v=0;for(unsigned i=0;i<4;++i)v|=uint32_t(*p++)<<(8*i);return true;
}
bool rd64(const uint8_t*& p,const uint8_t* end,uint64_t& v) noexcept {
    if(static_cast<size_t>(end-p)<8)return false;
    v=0;for(unsigned i=0;i<8;++i)v|=uint64_t(*p++)<<(8*i);return true;
}
uint32_t digest(const uint8_t* p,size_t n) noexcept {
    uint32_t h=2166136261u;for(size_t i=0;i<n;++i){h^=p[i];h*=16777619u;}return h;
}
plf_status export_checkpoint(pfn_navigation* n,uint8_t* dst,size_t capacity,
                             size_t* required) noexcept {
    return guarded(n,[&]() -> plf_status {
        if(!required)return PLF_INVALID_ARGUMENT;
        if(!n->current)return PLF_INVALID_STATE;
        const size_t bytes=48+static_cast<size_t>(n->depth)*16;
        *required=bytes;
        if(capacity<bytes)return PLF_BUFFER_TOO_SMALL;
        if(!dst)return PLF_INVALID_ARGUMENT;
        uint8_t* ptr=dst;
        wr32(ptr,0x314E4650u);wr32(ptr,1);
        wr64(ptr,n->root);wr64(ptr,n->current);wr64(ptr,n->focus);
        wr64(ptr,n->revision);wr32(ptr,n->depth);
        auto* crc=ptr;wr32(ptr,0);
        for(uint32_t i=0;i<n->depth;++i){
            wr64(ptr,n->history[i].route);
            wr64(ptr,n->history[i].focus);
        }
        const uint32_t hash=digest(crc+4,static_cast<size_t>(ptr-crc-4));
        for(unsigned i=0;i<4;++i)crc[i]=static_cast<uint8_t>(hash>>(8*i));
        return PLF_OK;
    });
}
plf_status import_checkpoint(pfn_navigation* n,const uint8_t* bytes,size_t size) noexcept {
    return guarded(n,[&]() -> plf_status {
        if(!bytes||size<48||size>48+PFN_MAX_HISTORY*16)return PLF_INVALID_ARGUMENT;
        const uint8_t* ptr=bytes,*end=bytes+size;
        uint32_t magic=0,version=0,count=0,hash=0;
        uint64_t root=0,current=0,focus=0,revision=0;
        if(!rd32(ptr,end,magic)||!rd32(ptr,end,version)||
           !rd64(ptr,end,root)||!rd64(ptr,end,current)||
           !rd64(ptr,end,focus)||!rd64(ptr,end,revision)||
           !rd32(ptr,end,count)||!rd32(ptr,end,hash))return PLF_INCOMPATIBLE_SCHEMA;
        if(magic!=0x314E4650u||version!=1||count>n->max_history||
           size!=48+count*16||!root||!current||!revision ||
           digest(bytes+48,size-48)!=hash)
            return PLF_INCOMPATIBLE_SCHEMA;
        const int root_i=route_at(n,root);
        if(root_i<0||n->routes[static_cast<size_t>(root_i)].parent||
           route_at(n,current)<0)return PLF_INCOMPATIBLE_SCHEMA;
        std::array<pfn_navigation::frame,PFN_MAX_HISTORY> next{};
        for(uint32_t i=0;i<count;++i){
            uint64_t id=0,node=0;
            if(!rd64(ptr,end,id)||!rd64(ptr,end,node)||route_at(n,id)<0)
                return PLF_INCOMPATIBLE_SCHEMA;
            next[i]={id,node};
        }
        if(ptr!=end)return PLF_INCOMPATIBLE_SCHEMA;
        n->root=root;n->current=current;n->focus=focus;
        n->depth=count;n->history=next;n->revision=revision+1;
        return PLF_OK;
    });
}
plf_status scroll_focus(pfn_navigation* n,pfn_viewport* view) noexcept {
    return guarded(n,[&]() -> plf_status {
        if(!view||view->struct_size!=sizeof(*view)||view->reserved||
           !std::isfinite(view->viewport_width)||
           !std::isfinite(view->content_width)||!std::isfinite(view->margin)||
           !std::isfinite(view->current_offset)||!std::isfinite(view->focus_begin)||
           !std::isfinite(view->focus_end)||view->viewport_width<=0||
           view->content_width<view->viewport_width||view->margin<0||
           view->margin>=view->viewport_width*0.5f||
           view->focus_begin<0||view->focus_end<view->focus_begin||
           view->focus_end>view->content_width)return PLF_INVALID_ARGUMENT;
        const float max_offset=view->content_width-view->viewport_width;
        float offset=std::clamp(view->current_offset,0.f,max_offset);
        if(view->focus_begin<offset+view->margin)
            offset=std::max(0.f,view->focus_begin-view->margin);
        else if(view->focus_end>offset+view->viewport_width-view->margin)
            offset=std::min(max_offset,view->focus_end-view->viewport_width+view->margin);
        view->new_offset=std::clamp(offset,0.f,max_offset);
        return PLF_OK;
    });
}
plf_status focus_move(pfn_navigation* n,pxc_runtime* engine,uint32_t direction,
                      uint64_t* out) noexcept {
    return guarded(n,[&]() -> plf_status {
        if(!engine||!out||!n->current)return PLF_INVALID_ARGUMENT;
        const auto* api=pxc_get_api(PXC_ABI_MAJOR,PXC_ABI_MINOR);
        if(!api||api->struct_size<sizeof(pxc_api_v1))return PLF_INCOMPATIBLE_SERVICE;
        uint64_t node=0;
        const auto s=api->focus_move(engine,direction,&node);
        if(s!=PLF_OK)return s;
        n->focus=node;++n->revision;*out=node;
        return PLF_OK;
    });
}
plf_status transition(pfn_navigation* n,pxc_runtime* engine,uint64_t target,
                      pxc_motion* motion) noexcept {
    return guarded(n,[&]() -> plf_status {
        if(!n->current||route_at(n,target)<0)return PLF_INVALID_ARGUMENT;
        if(n->depth>=n->max_history)return PLF_QUEUE_FULL;
        if(motion){
            if(!engine||motion->struct_size!=sizeof(*motion))return PLF_INVALID_ARGUMENT;
            const auto* api=pxc_get_api(PXC_ABI_MAJOR,PXC_ABI_MINOR);
            if(!api||api->struct_size<sizeof(pxc_api_v1))return PLF_INCOMPATIBLE_SERVICE;
            const auto status=api->motion_start(engine,motion);
            if(status!=PLF_OK)return status;
        }
        n->history[n->depth++]={n->current,n->focus};
        n->current=target;n->focus=0;++n->revision;
        return PLF_OK;
    });
}
const pfn_api_v1 table{
    sizeof(pfn_api_v1),PFN_ABI_MAJOR,PFN_ABI_MINOR,
    create_nav,destroy_nav,define,enter_root,push,replace,back,
    open_link,focus_set,snapshot,reset_to_root,
    export_checkpoint,import_checkpoint,scroll_focus,focus_move,transition
};
} // namespace
extern "C" const pfn_api_v1* pfn_get_api(uint32_t major,uint32_t minor) {
    return major==PFN_ABI_MAJOR&&minor<=PFN_ABI_MINOR?&table:nullptr;
}
