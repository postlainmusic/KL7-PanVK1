#include "framework/navigation/abi/postlain_navigation.h"
#include <array>
#include <atomic>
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
const pfn_api_v1 table{
    sizeof(pfn_api_v1),PFN_ABI_MAJOR,PFN_ABI_MINOR,
    create_nav,destroy_nav,define,enter_root,push,replace,back,
    open_link,focus_set,snapshot,reset_to_root
};
} // namespace
extern "C" const pfn_api_v1* pfn_get_api(uint32_t major,uint32_t minor) {
    return major==PFN_ABI_MAJOR&&minor<=PFN_ABI_MINOR?&table:nullptr;
}
