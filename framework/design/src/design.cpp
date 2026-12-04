#include "framework/design/abi/postlain_design.h"
#include <atomic>
#include <new>
struct pfdg_design {
  std::atomic_flag gate=ATOMIC_FLAG_INIT;
  pxc_runtime* composer=nullptr;
  const pxc_api_v1* api=nullptr;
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
const pfdg_api_v1 api{sizeof(pfdg_api_v1),PFDG_ABI_MAJOR,PFDG_ABI_MINOR,
                      create,destroy,style,visual,motion,cancel_motion,preferences};
}
extern "C" const pfdg_api_v1* pfdg_get_api(uint32_t major,uint32_t minor){
  return major==PFDG_ABI_MAJOR&&minor<=PFDG_ABI_MINOR?&api:nullptr;
}
