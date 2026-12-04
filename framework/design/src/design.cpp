#include "framework/design/abi/postlain_design.h"
#include <atomic>
#include <new>
struct pfdg_design {
  std::atomic_flag gate=ATOMIC_FLAG_INIT;
  pxc_runtime* composer=nullptr;
  const pxc_api_v1* api=nullptr;
  pfdg_brand_token brand{sizeof(pfdg_brand_token),0,0,0xc4c8d0ffu,0x151a24ffu,700,1000};
};
namespace {
template<typename F> plf_status with(pfdg_design* d,F&& fn) noexcept {
  if(!d)return PLF_INVALID_ARGUMENT;
  if(d->gate.test_and_set(std::memory_order_acquire))return PLF_INVALID_STATE;
  plf_status r=PLF_INTERNAL_ERROR;
  try{r=fn();}catch(...){r=PLF_INTERNAL_ERROR;}
  d->gate.clear(std::memory_order_release);return r;
}
plf_status create(pxc_runtime* composer,pfdg_design** out) noexcept {
  if(!out)return PLF_INVALID_ARGUMENT;
  *out=nullptr;
  if(!composer)return PLF_INVALID_ARGUMENT;
  const auto* api=pxc_get_api(PXC_ABI_MAJOR,PXC_ABI_MINOR);
  if(!api||api->struct_size<sizeof(pxc_api_v1))return PLF_INCOMPATIBLE_SERVICE;
  auto* d=new(std::nothrow)pfdg_design();
  if(!d)return PLF_OUT_OF_MEMORY;
  d->composer=composer;d->api=api;*out=d;return PLF_OK;
}
plf_status destroy(pfdg_design** ptr) noexcept {
  if(!ptr||!*ptr)return PLF_INVALID_ARGUMENT;
  auto* d=*ptr;
  if(d->gate.test_and_set(std::memory_order_acquire))return PLF_INVALID_STATE;
  delete d;*ptr=nullptr;return PLF_OK;
}
plf_status style(pfdg_design* d,const pxc_style* v) noexcept {
  return with(d,[&](){return d->api->style_set(d->composer,v);});
}
plf_status visual(pfdg_design* d,const pxc_visual_profile* v) noexcept {
  return with(d,[&](){return d->api->visual_profile_set(d->composer,v);});
}
plf_status motion(pfdg_design* d,pxc_motion* m) noexcept {
  return with(d,[&](){return d->api->motion_start(d->composer,m);});
}
plf_status cancel_motion(pfdg_design* d,uint64_t id) noexcept {
  return with(d,[&](){return d->api->motion_cancel(d->composer,id);});
}
plf_status preferences(pfdg_design* d,const pxc_preferences* prefs) noexcept {
  return with(d,[&](){return d->api->preferences_set(d->composer,prefs);});
}
plf_status set_brand(pfdg_design* d,const pfdg_brand_token* b) noexcept {
  return with(d,[&]() -> plf_status {
    if(!b||b->struct_size!=sizeof(*b)||b->reserved||
       !b->immutable_asset_id||b->metal_intensity_per_mille>1000||
       b->animation_per_mille>1000)return PLF_INVALID_ARGUMENT;
    /* Reference to an immutable first-party asset ID is only metadata.
     * No writable bytes or community theme registration is accepted. */
    if(d->brand.immutable_asset_id&&d->brand.immutable_asset_id!=b->immutable_asset_id)
      return PLF_INVALID_STATE;
    d->brand=*b;
    return PLF_OK;
  });
}
plf_status get_brand(pfdg_design* d,pfdg_brand_token* out) noexcept {
  return with(d,[&]() -> plf_status {
    if(!out||out->struct_size!=sizeof(*out))return PLF_INVALID_ARGUMENT;
    *out=d->brand;return PLF_OK;
  });
}
plf_status primitive(pfdg_design* d,const pfdg_primitive* p,uint64_t* out) noexcept {
  return with(d,[&]() -> plf_status {
    if(!p||p->struct_size!=sizeof(*p)||!out||
       p->kind<PFDG_ELEMENT_PANEL||p->kind>PFDG_ELEMENT_LABEL||
       p->label.size>95||(p->label.size&&!p->label.data))
      return PLF_INVALID_ARGUMENT;
    char name[96]{};
    for(size_t i=0;i<p->label.size;++i)name[i]=p->label.data[i];
    pxc_component node{};
    node.struct_size=sizeof(node);
    node.kind=p->kind==PFDG_ELEMENT_PANEL?PXC_COMPONENT_CARD:
      p->kind==PFDG_ELEMENT_BUTTON?PXC_COMPONENT_BUTTON:PXC_COMPONENT_LABEL;
    node.style_id=p->style_id;node.flags=p->flags;node.parent=p->parent;
    node.x=p->x;node.y=p->y;node.width=p->width;node.height=p->height;
    node.label_utf8=name;
    return d->api->component_create(d->composer,&node,out);
  });
}
const pfdg_api_v1 api{sizeof(pfdg_api_v1),PFDG_ABI_MAJOR,PFDG_ABI_MINOR,
                      create,destroy,style,visual,motion,cancel_motion,preferences,
                      set_brand,get_brand,primitive};
}
extern "C" const pfdg_api_v1* pfdg_get_api(uint32_t major,uint32_t minor){
  return major==PFDG_ABI_MAJOR&&minor<=PFDG_ABI_MINOR?&api:nullptr;
}
