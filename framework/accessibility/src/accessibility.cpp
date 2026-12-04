#include "framework/accessibility/abi/postlain_accessibility.h"
#include <atomic>
#include <new>
struct pfa11y_session {
 std::atomic_flag gate=ATOMIC_FLAG_INIT;
 pxc_runtime* engine=nullptr;
 const pxc_api_v1* api=nullptr;
 pxc_preferences preferences{sizeof(pxc_preferences),60,PXC_PREFERENCE_BALANCED,0,0,0,1,1};
 uint32_t text_scale=1000;
};
namespace {
plf_status create(pxc_runtime* engine,pfa11y_session** out) noexcept {
 if(!out)return PLF_INVALID_ARGUMENT;*out=nullptr;if(!engine)return PLF_INVALID_ARGUMENT;
 const auto* api=pxc_get_api(PXC_ABI_MAJOR,PXC_ABI_MINOR);
 if(!api||api->struct_size<sizeof(pxc_api_v1))return PLF_INCOMPATIBLE_SERVICE;
 auto* s=new(std::nothrow)pfa11y_session();if(!s)return PLF_OUT_OF_MEMORY;
 s->engine=engine;s->api=api;*out=s;return PLF_OK;
}
plf_status destroy(pfa11y_session** out) noexcept {
 if(!out||!*out)return PLF_INVALID_ARGUMENT;
 auto* s=*out;if(s->gate.test_and_set(std::memory_order_acquire))return PLF_INVALID_STATE;
 delete s;*out=nullptr;return PLF_OK;
}
template<typename F> plf_status guarded(pfa11y_session* s,F&& fn) noexcept {
 if(!s)return PLF_INVALID_ARGUMENT;
 if(s->gate.test_and_set(std::memory_order_acquire))return PLF_INVALID_STATE;
 plf_status r=PLF_INTERNAL_ERROR;try{r=fn();}catch(...){r=PLF_INTERNAL_ERROR;}
 s->gate.clear(std::memory_order_release);return r;
}
plf_status semantic(pfa11y_session* s,uint64_t id,pxc_accessibility* out) noexcept {
 return guarded(s,[&](){return s->api->accessibility_get(s->engine,id,out);});
}
plf_status focus(pfa11y_session* s,uint64_t id) noexcept {
 return guarded(s,[&](){return s->api->focus_set(s->engine,id);});
}
plf_status policy(pfa11y_session* s,const pfa11y_policy* p) noexcept {
 return guarded(s,[&]() -> plf_status {
  if(!p||p->struct_size!=sizeof(*p)||p->text_scale_per_mille<500||
     p->text_scale_per_mille>2500||p->high_contrast>1||p->reduce_motion>1)
      return PLF_INVALID_ARGUMENT;
  auto next=s->preferences;next.high_contrast=p->high_contrast;next.reduce_motion=p->reduce_motion;
  const auto r=s->api->preferences_set(s->engine,&next);
  if(r==PLF_OK){s->preferences=next;s->text_scale=p->text_scale_per_mille;}
  return r;
 });
}
const pfa11y_api_v1 api{sizeof(pfa11y_api_v1),PFA11Y_ABI_MAJOR,PFA11Y_ABI_MINOR,
 create,destroy,semantic,focus,policy};
}
extern "C" const pfa11y_api_v1* pfa11y_get_api(uint32_t a,uint32_t b){
 return a==PFA11Y_ABI_MAJOR&&b<=PFA11Y_ABI_MINOR?&api:nullptr;
}
