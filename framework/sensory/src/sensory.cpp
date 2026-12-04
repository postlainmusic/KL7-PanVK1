#include "framework/sensory/abi/postlain_sensory.h"
#include <atomic>
#include <new>
struct pfsn_session {
  std::atomic_flag gate=ATOMIC_FLAG_INIT;
  pxc_runtime* engine=nullptr;
  const pxc_api_v1* api=nullptr;
  pfsn_focus focus{sizeof(pfsn_focus),1,1,0,0,1,{0,0}};
};
namespace {
template<typename F> plf_status with(pfsn_session* s,F&& fn) noexcept {
  if(!s)return PLF_INVALID_ARGUMENT;
  if(s->gate.test_and_set(std::memory_order_acquire))return PLF_INVALID_STATE;
  plf_status r=PLF_INTERNAL_ERROR;
  try{r=fn();}catch(...){r=PLF_INTERNAL_ERROR;}
  s->gate.clear(std::memory_order_release);return r;
}
plf_status create(pxc_runtime* e,pfsn_session** out) noexcept {
  if(!out)return PLF_INVALID_ARGUMENT;
  *out=nullptr;
  if(!e)return PLF_INVALID_ARGUMENT;
  const auto* a=pxc_get_api(PXC_ABI_MAJOR,PXC_ABI_MINOR);
  if(!a||a->struct_size<sizeof(pxc_api_v1))return PLF_INCOMPATIBLE_SERVICE;
  auto* s=new(std::nothrow)pfsn_session();
  if(!s)return PLF_OUT_OF_MEMORY;
  s->engine=e;s->api=a;*out=s;return PLF_OK;
}
plf_status destroy(pfsn_session** out) noexcept {
  if(!out||!*out)return PLF_INVALID_ARGUMENT;
  auto* s=*out;
  if(s->gate.test_and_set(std::memory_order_acquire))return PLF_INVALID_STATE;
  delete s;*out=nullptr;return PLF_OK;
}
plf_status preferences(pfsn_session* s,const pxc_preferences* v) noexcept {
  return with(s,[&](){return s->api->preferences_set(s->engine,v);});
}
plf_status play(pfsn_session* s,pxc_sonic_cue* v) noexcept {
  return with(s,[&](){return s->api->sonic_play(s->engine,v);});
}
plf_status haptic(pfsn_session* s,const pxc_haptic_cue* v) noexcept {
  return with(s,[&](){return s->api->haptic_schedule(s->engine,v);});
}
plf_status flush(pfsn_session* s,uint64_t t,pxc_haptic_output cb,void* u) noexcept {
  return with(s,[&](){return s->api->haptic_flush(s->engine,t,cb,u);});
}
plf_status mix(pfsn_session* s,int16_t* out,uint32_t frames,uint64_t t) noexcept {
  return with(s,[&](){return s->api->sonic_mix(s->engine,out,frames,t);});
}
plf_status submit(pfsn_session* s,uint32_t frames,uint64_t t) noexcept {
  return with(s,[&](){return s->api->sonic_submit(s->engine,frames,t);});
}
plf_status focus_update(pfsn_session* s,const pfsn_focus* f) noexcept {
  return with(s,[&]() -> plf_status {
    if(!f||f->struct_size!=sizeof(*f)||f->reserved[0]||f->reserved[1]||
       f->foreground>1||f->audio_focused>1||f->muted>1||
       f->reduce_motion>1||f->allow_haptics>1)return PLF_INVALID_ARGUMENT;
    s->focus=*f;return PLF_OK;
  });
}
plf_status feedback(pfsn_session* s,uint32_t kind,pxc_sonic_cue* sound,
                    const pxc_haptic_cue* haptic) noexcept {
  return with(s,[&]() -> plf_status {
    if(kind==0||kind>16)return PLF_INVALID_ARGUMENT;
    if(!s->focus.foreground)return PLF_INVALID_STATE;
    if(sound&&s->focus.audio_focused&&!s->focus.muted){
      const auto status=s->api->sonic_play(s->engine,sound);
      if(status!=PLF_OK)return status;
    }
    if(haptic&&s->focus.allow_haptics&&!s->focus.reduce_motion)
      return s->api->haptic_schedule(s->engine,haptic);
    return PLF_OK;
  });
}
const pfsn_api_v1 api{sizeof(pfsn_api_v1),PFSN_ABI_MAJOR,PFSN_ABI_MINOR,
                       create,destroy,preferences,play,haptic,flush,mix,submit,
                       focus_update,feedback};
}
extern "C" const pfsn_api_v1* pfsn_get_api(uint32_t major,uint32_t minor){
  return major==PFSN_ABI_MAJOR&&minor<=PFSN_ABI_MINOR?&api:nullptr;
}
