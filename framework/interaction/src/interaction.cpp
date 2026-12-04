#include "framework/interaction/abi/postlain_interaction.h"
#include <array>
#include <atomic>
#include <cmath>
#include <new>
#include <utility>

struct pfi_input {
  struct mapping {uint32_t src=0,dst=0,deadzone=0;};
  std::atomic_flag gate=ATOMIC_FLAG_INIT;
  pxc_runtime* composer=nullptr;
  const pxc_api_v1* api=nullptr;
  std::array<mapping,PFI_INPUT_MAX_MAPS> maps{};
  uint32_t count=0,device=0;
  uint64_t accepted=0,rejected=0,last=0;
  pfi_input_policy policy{sizeof(pfi_input_policy),8,50000000,100000000,{0,0}};
  uint64_t last_key_dispatch=0,last_dispatch_ns=0,last_latency_ns=0,max_latency_ns=0;
  uint64_t observed=0;
  float touch_x=0,touch_y=0;
  bool touch_down=false;
  uint64_t touch_started=0,last_repeat=0;
  pfi_gesture gesture{};
  bool gesture_pending=false;
};
namespace {
template<typename F> plf_status with(pfi_input* s,F&& f) noexcept {
  if(!s)return PLF_INVALID_ARGUMENT;
  if(s->gate.test_and_set(std::memory_order_acquire))return PLF_INVALID_STATE;
  plf_status r=PLF_INTERNAL_ERROR;
  try{r=std::forward<F>(f)();}
  catch(const std::bad_alloc&){r=PLF_OUT_OF_MEMORY;}
  catch(...){r=PLF_INTERNAL_ERROR;}
  s->gate.clear(std::memory_order_release);return r;
}
plf_status create(pxc_runtime* engine,pfi_input** out) noexcept {
  if(!out)return PLF_INVALID_ARGUMENT;
  *out=nullptr;
  if(!engine)return PLF_INVALID_ARGUMENT;
  const auto* api=pxc_get_api(PXC_ABI_MAJOR,PXC_ABI_MINOR);
  if(!api||api->struct_size<sizeof(pxc_api_v1))return PLF_INCOMPATIBLE_SERVICE;
  auto* p=new(std::nothrow)pfi_input();
  if(!p)return PLF_OUT_OF_MEMORY;
  p->composer=engine;p->api=api;*out=p;return PLF_OK;
}
plf_status destroy(pfi_input** out) noexcept {
  if(!out||!*out)return PLF_INVALID_ARGUMENT;
  auto* s=*out;
  if(s->gate.test_and_set(std::memory_order_acquire))return PLF_INVALID_STATE;
  delete s;*out=nullptr;return PLF_OK;
}
plf_status remap(pfi_input* s,const pfi_input_profile* p) noexcept {
  return with(s,[&]() -> plf_status {
    if(!p||p->struct_size!=sizeof(*p)||!p->source_code||
       p->deadzone_per_mille>950)return PLF_INVALID_ARGUMENT;
    for(uint32_t i=0;i<s->count;++i)if(s->maps[i].src==p->source_code) {
      if(!p->mapped_code) {
        for(uint32_t j=i+1;j<s->count;++j)s->maps[j-1]=s->maps[j];
        s->maps[--s->count]={};
      }else{s->maps[i]={p->source_code,p->mapped_code,p->deadzone_per_mille};}
      return PLF_OK;
    }
    if(!p->mapped_code)return PLF_NOT_FOUND;
    if(s->count==PFI_INPUT_MAX_MAPS)return PLF_QUEUE_FULL;
    s->maps[s->count++]={p->source_code,p->mapped_code,p->deadzone_per_mille};
    return PLF_OK;
  });
}
plf_status dispatch(pfi_input* s,const pfi_input_event* ev) noexcept {
  return with(s,[&]() -> plf_status {
    if(!ev||ev->struct_size!=sizeof(*ev)||
       ev->device_kind<PFI_INPUT_TOUCH||ev->device_kind>PFI_INPUT_GAMEPAD||
       ev->action<PXC_INPUT_DOWN||ev->action>PXC_INPUT_MOVE||
       !std::isfinite(ev->x)||!std::isfinite(ev->y)||
       ev->timestamp_ns<s->last) {++s->rejected;return PLF_INVALID_ARGUMENT;}
    pxc_input translated{};
    translated.struct_size=sizeof(translated);
    translated.kind=ev->device_kind==PFI_INPUT_TOUCH||
                    ev->device_kind==PFI_INPUT_MOUSE?
                    PLE_EVENT_POINTER:ev->device_kind==PFI_INPUT_GAMEPAD?
                    PLE_EVENT_GAMEPAD:PLE_EVENT_KEY;
    translated.code=ev->code;
    translated.action=ev->action;
    translated.timestamp_ns=ev->timestamp_ns;
    translated.x=ev->x;translated.y=ev->y;
    translated.value=ev->value;
    /* Key mappings are applied once; no duplication of Composition remap. */
    for(uint32_t i=0;i<s->count;++i)if(s->maps[i].src==ev->code) {
      const auto& map=s->maps[i];
      translated.code=map.dst;
      if(ev->device_kind==PFI_INPUT_GAMEPAD&&ev->action==PXC_INPUT_MOVE) {
        const float dead=static_cast<float>(map.deadzone)/1000.f;
        if(std::fabs(translated.x)<dead)translated.x=0.f;
        if(std::fabs(translated.y)<dead)translated.y=0.f;
      }
      break;
    }
    const auto result=s->api->input(s->composer,&translated);
    if(result==PLF_OK) {
      ++s->accepted;s->last=ev->timestamp_ns;s->device=ev->device_kind;
      if(ev->device_kind==PFI_INPUT_TOUCH||ev->device_kind==PFI_INPUT_MOUSE){
        if(ev->action==PXC_INPUT_DOWN){
          s->touch_down=true;s->touch_x=ev->x;s->touch_y=ev->y;
          s->touch_started=ev->timestamp_ns;
        }else if(ev->action==PXC_INPUT_UP&&s->touch_down){
          const float dx=ev->x-s->touch_x,dy=ev->y-s->touch_y;
          const float dist=std::sqrt(dx*dx+dy*dy);
          const uint32_t kind=dist>=s->policy.gesture_min_distance_px?
             PFI_GESTURE_SWIPE:
             ev->timestamp_ns-s->touch_started>=500000000ull?
             PFI_GESTURE_LONG_PRESS:PFI_GESTURE_TAP;
          s->gesture={sizeof(pfi_gesture),kind,s->touch_x,s->touch_y,
                      ev->x,ev->y,s->touch_started,ev->timestamp_ns};
          s->gesture_pending=true;s->touch_down=false;
        }
      }
    }
    else ++s->rejected;
    return result;
  });
}
plf_status snapshot(pfi_input* s,pfi_input_snapshot* out) noexcept {
  return with(s,[&]() -> plf_status {
    if(!out||out->struct_size!=sizeof(*out))return PLF_INVALID_ARGUMENT;
    *out={sizeof(*out),s->device,s->count,0,s->accepted,s->rejected,s->last};
    return PLF_OK;
  });
}
plf_status set_policy(pfi_input* s,const pfi_input_policy* p) noexcept {
  return with(s,[&]() -> plf_status {
    if(!p||p->struct_size!=sizeof(*p)||p->reserved[0]||p->reserved[1]||
       p->gesture_min_distance_px>1024||
       p->debounce_ns>1000000000ull||p->repeat_ns>10000000000ull)
      return PLF_INVALID_ARGUMENT;
    s->policy=*p;return PLF_OK;
  });
}
plf_status dispatch_at(pfi_input* s,const pfi_input_event* ev,uint64_t now) noexcept {
  if(!s)return PLF_INVALID_ARGUMENT;
  if(!ev||ev->struct_size!=sizeof(*ev)||now<ev->timestamp_ns)return PLF_INVALID_ARGUMENT;
  /* No nested gate: dispatch already handles event serialization.
   * Host clock must share the origin of input event timestamps. */
  if(ev->device_kind==PFI_INPUT_KEYBOARD && ev->action==PXC_INPUT_DOWN &&
     s->last_key_dispatch && ev->timestamp_ns>=s->last_key_dispatch &&
     ev->timestamp_ns-s->last_key_dispatch<s->policy.debounce_ns)
     return PLF_OK;
  const auto result=dispatch(s,ev);
  if(result!=PLF_OK)return result;
  if(ev->device_kind==PFI_INPUT_KEYBOARD && ev->action==PXC_INPUT_DOWN)
    s->last_key_dispatch=ev->timestamp_ns;
  ++s->observed;
  s->last_dispatch_ns=now;s->last_latency_ns=now-ev->timestamp_ns;
  if(s->last_latency_ns>s->max_latency_ns)s->max_latency_ns=s->last_latency_ns;
  return PLF_OK;
}
plf_status latency(pfi_input* s,pfi_input_latency* out) noexcept {
  return with(s,[&]() -> plf_status {
    if(!out||out->struct_size!=sizeof(*out))return PLF_INVALID_ARGUMENT;
    *out={sizeof(*out),static_cast<uint32_t>(
      s->observed>UINT32_MAX?UINT32_MAX:s->observed),{0,0},
      s->last,s->last_dispatch_ns,s->last_latency_ns,s->max_latency_ns};
    return PLF_OK;
  });
}
plf_status gesture_poll(pfi_input* s,pfi_gesture* out) noexcept {
  return with(s,[&]() -> plf_status {
    if(!out||out->struct_size!=sizeof(*out))return PLF_INVALID_ARGUMENT;
    if(!s->gesture_pending)return PLF_NOT_FOUND;
    *out=s->gesture;s->gesture_pending=false;
    return PLF_OK;
  });
}
plf_status repeat(pfi_input* s,const pfi_input_event* ev,uint64_t now) noexcept {
  if(!s||!ev||ev->struct_size!=sizeof(*ev)||now<ev->timestamp_ns||
     ev->action!=PXC_INPUT_DOWN)return PLF_INVALID_ARGUMENT;
  if(s->last_repeat && now>=s->last_repeat &&
     now-s->last_repeat<s->policy.repeat_ns)return PLF_OK;
  const auto result=dispatch_at(s,ev,now);
  if(result==PLF_OK)s->last_repeat=now;
  return result;
}
const pfi_input_api_v1 api{sizeof(pfi_input_api_v1),
  PFI_INPUT_ABI_MAJOR,PFI_INPUT_ABI_MINOR,
  create,destroy,remap,dispatch,snapshot,set_policy,dispatch_at,latency,
  gesture_poll,repeat};
}
extern "C" const pfi_input_api_v1* pfi_input_get_api(uint32_t major,uint32_t min_minor){
  return major==PFI_INPUT_ABI_MAJOR&&min_minor<=PFI_INPUT_ABI_MINOR?&api:nullptr;
}
