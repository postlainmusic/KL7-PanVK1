#include "framework/ecosystem/abi/postlain_ecosystem_social.h"
#include <array>
#include <atomic>
#include <new>
#include <utility>
struct pfes_social {
 std::atomic_flag gate=ATOMIC_FLAG_INIT;
 std::array<pfes_peer,PFES_MAX_PEERS> peers{};
 std::array<pfes_handoff,PFES_MAX_HANDOFFS> handoffs{};
};
namespace {
template<typename F> plf_status guarded(pfes_social* s,F&& fn) noexcept {
 if(!s)return PLF_INVALID_ARGUMENT;
 if(s->gate.test_and_set(std::memory_order_acquire))return PLF_INVALID_STATE;
 plf_status r=PLF_INTERNAL_ERROR;try{r=std::forward<F>(fn)();}
 catch(...){r=PLF_INTERNAL_ERROR;}
 s->gate.clear(std::memory_order_release);return r;
}
plf_status create(pfes_social** out) noexcept {
 if(!out)return PLF_INVALID_ARGUMENT;
 *out=new(std::nothrow)pfes_social();
 return *out?PLF_OK:PLF_OUT_OF_MEMORY;
}
plf_status destroy(pfes_social** out) noexcept {
 if(!out||!*out)return PLF_INVALID_ARGUMENT;
 auto* s=*out;if(s->gate.test_and_set(std::memory_order_acquire))
  return PLF_INVALID_STATE;
 delete s;*out=nullptr;return PLF_OK;
}
pfes_peer* peer_find(pfes_social* s,uint64_t id) noexcept {
 for(auto& p:s->peers)if(p.id==id)return &p;
 return nullptr;
}
pfes_handoff* offer_find(pfes_social* s,uint64_t session) noexcept {
 for(auto& h:s->handoffs)if(h.session_id==session)return &h;
 return nullptr;
}
plf_status peer_update(pfes_social* s,const pfes_peer* p) noexcept {
 return guarded(s,[&]() -> plf_status {
  if(!p||p->struct_size!=sizeof(*p)||!p->id||p->flags||
     p->presence>PFES_PEER_BUSY||p->consent>1||!p->expires_ns)
     return PLF_INVALID_ARGUMENT;
  auto* slot=peer_find(s,p->id);
  if(!slot)for(auto& x:s->peers)if(!x.id){slot=&x;break;}
  if(!slot)return PLF_QUEUE_FULL;
  *slot=*p;return PLF_OK;
 });
}
plf_status peer_remove(pfes_social* s,uint64_t id) noexcept {
 return guarded(s,[&]() -> plf_status {
  auto* slot=peer_find(s,id);if(!slot)return PLF_NOT_FOUND;
  *slot={};
  for(auto& h:s->handoffs)if(h.peer_id==id)h={};
  return PLF_OK;
 });
}
plf_status peer(pfes_social* s,uint64_t id,pfes_peer* out) noexcept {
 return guarded(s,[&]() -> plf_status {
  if(!out||out->struct_size!=sizeof(*out))return PLF_INVALID_ARGUMENT;
  const auto* p=peer_find(s,id);if(!p)return PLF_NOT_FOUND;
  *out=*p;return PLF_OK;
 });
}
plf_status offer(pfes_social* s,const pfes_handoff* h) noexcept {
 return guarded(s,[&]() -> plf_status {
  if(!h||h->struct_size!=sizeof(*h)||!h->peer_id||!h->session_id||
     !h->source_platform||!h->target_platform||
     h->permission<PFES_PERMISSION_VIEW||h->permission>PFES_PERMISSION_CONTROL||
     !h->expiry_ns||h->requires_confirmation!=1||h->accepted)
     return PLF_INVALID_ARGUMENT;
  const auto* p=peer_find(s,h->peer_id);
  if(!p||!p->consent||
     (p->capabilities&h->capabilities)!=h->capabilities||
     offer_find(s,h->session_id))return PLF_INVALID_STATE;
  for(auto& slot:s->handoffs)if(!slot.session_id){
   slot=*h;return PLF_OK;
  }
  return PLF_QUEUE_FULL;
 });
}
plf_status accept(pfes_social* s,uint64_t session,uint64_t peer_id,uint64_t now) noexcept {
 return guarded(s,[&]() -> plf_status {
  auto* h=offer_find(s,session);
  auto* p=peer_find(s,peer_id);
  if(!h||!p||h->peer_id!=peer_id||!p->consent||
     now>=h->expiry_ns||now>=p->expires_ns||
     (p->capabilities&h->capabilities)!=h->capabilities)
     return PLF_INVALID_STATE;
  h->accepted=1;return PLF_OK;
 });
}
plf_status handoff_get(pfes_social* s,uint64_t session,pfes_handoff* out) noexcept {
 return guarded(s,[&]() -> plf_status {
  if(!out||out->struct_size!=sizeof(*out))return PLF_INVALID_ARGUMENT;
  const auto* h=offer_find(s,session);if(!h)return PLF_NOT_FOUND;
  *out=*h;return PLF_OK;
 });
}
plf_status revoke(pfes_social* s,uint64_t session) noexcept {
 return guarded(s,[&]() -> plf_status {
  auto* h=offer_find(s,session);if(!h)return PLF_NOT_FOUND;
  *h={};return PLF_OK;
 });
}
const pfes_api_v1 api{sizeof(pfes_api_v1),PFES_ABI_MAJOR,PFES_ABI_MINOR,
 create,destroy,peer_update,peer_remove,peer,offer,accept,handoff_get,revoke};
}
extern "C" const pfes_api_v1* pfes_get_api(uint32_t a,uint32_t b){
 return a==PFES_ABI_MAJOR&&b<=PFES_ABI_MINOR?&api:nullptr;
}
