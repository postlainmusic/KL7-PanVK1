#include "framework/ecosystem/abi/postlain_ecosystem_orchestration.h"
#include <array>
#include <atomic>
#include <new>
#include <utility>
struct pfeo_orchestrator {
 std::atomic_flag gate=ATOMIC_FLAG_INIT;
 struct delta_entry {pfeo_delta item{};bool used=false;};
 std::array<delta_entry,PFEO_MAX_DELTAS> deltas{};
 std::array<pfeo_policy,PFEO_MAX_POLICIES> rules{};
 uint32_t rule_count=0;
};
namespace {
template<typename F> plf_status with(pfeo_orchestrator* o,F&& fn) noexcept {
 if(!o)return PLF_INVALID_ARGUMENT;
 if(o->gate.test_and_set(std::memory_order_acquire))return PLF_INVALID_STATE;
 plf_status r=PLF_INTERNAL_ERROR;
 try{r=std::forward<F>(fn)();}catch(...){r=PLF_INTERNAL_ERROR;}
 o->gate.clear(std::memory_order_release);return r;
}
plf_status create(pfeo_orchestrator** out) noexcept {
 if(!out)return PLF_INVALID_ARGUMENT;
 *out=new(std::nothrow)pfeo_orchestrator();
 return *out?PLF_OK:PLF_OUT_OF_MEMORY;
}
plf_status destroy(pfeo_orchestrator** out) noexcept {
 if(!out||!*out)return PLF_INVALID_ARGUMENT;
 auto* o=*out;if(o->gate.test_and_set(std::memory_order_acquire))
  return PLF_INVALID_STATE;
 delete o;*out=nullptr;return PLF_OK;
}
plf_status add(pfeo_orchestrator* o,const pfeo_delta* v) noexcept {
 return with(o,[&]() -> plf_status {
  if(!v||v->struct_size!=sizeof(*v)||!v->id||!v->category||
     (v->operation!=1&&v->operation!=2)||v->authorized!=1||
     v->encrypted!=1||!v->created_ns||v->updated_revision<v->base_revision)
     return PLF_INVALID_ARGUMENT;
  for(auto& d:o->deltas)if(d.used&&d.item.id==v->id)return PLF_ALREADY_EXISTS;
  for(auto& d:o->deltas)if(!d.used){d={*v,true};return PLF_OK;}
  return PLF_QUEUE_FULL;
 });
}
plf_status next(pfeo_orchestrator* o,uint32_t consent,uint32_t network,
                pfeo_delta* out) noexcept {
 return with(o,[&]() -> plf_status {
  if(consent>1||network>1||!out||out->struct_size!=sizeof(*out))
    return PLF_INVALID_ARGUMENT;
  if(!consent||!network)return PLF_INVALID_STATE;
  const pfeo_delta* best=nullptr;
  for(const auto& d:o->deltas)if(d.used)
   if(!best||d.item.created_ns<best->created_ns)best=&d.item;
  if(!best)return PLF_NOT_FOUND;
  *out=*best;return PLF_OK;
 });
}
plf_status ack(pfeo_orchestrator* o,uint64_t id,uint64_t revision) noexcept {
 return with(o,[&]() -> plf_status {
  for(auto& d:o->deltas)if(d.used&&d.item.id==id){
   if(!revision||revision<d.item.updated_revision)return PLF_INVALID_STATE;
   d={};return PLF_OK;
  }
  return PLF_NOT_FOUND;
 });
}
plf_status reject(pfeo_orchestrator* o,uint64_t id) noexcept {
 return with(o,[&]() -> plf_status {
  for(auto& d:o->deltas)if(d.used&&d.item.id==id){d={};return PLF_OK;}
  return PLF_NOT_FOUND;
 });
}
plf_status register_policy(pfeo_orchestrator* o,const pfeo_policy* p) noexcept {
 return with(o,[&]() -> plf_status {
  if(!p||p->struct_size!=sizeof(*p)||!p->rule_id||
     !p->event_id||!p->action_code||p->flags||p->reserved)return PLF_INVALID_ARGUMENT;
  for(uint32_t i=0;i<o->rule_count;++i)
   if(o->rules[i].rule_id==p->rule_id)return PLF_ALREADY_EXISTS;
  if(o->rule_count==PFEO_MAX_POLICIES)return PLF_QUEUE_FULL;
  o->rules[o->rule_count++]=*p;return PLF_OK;
 });
}
plf_status decide(pfeo_orchestrator* o,uint64_t event,uint64_t caps,
                  uint64_t budget,pfeo_decision* out) noexcept {
 return with(o,[&]() -> plf_status {
  if(!event||!out||out->struct_size!=sizeof(*out))return PLF_INVALID_ARGUMENT;
  pfeo_decision decision{};
  decision.struct_size=sizeof(decision);decision.event_id=event;
  const pfeo_policy* best=nullptr;
  for(uint32_t i=0;i<o->rule_count;++i){
   const auto& r=o->rules[i];
   if(r.event_id!=event)continue;
   if(!best||r.priority>best->priority||
      (r.priority==best->priority&&r.rule_id<best->rule_id))best=&r;
  }
  if(!best){decision.status=PFEO_DECISION_DENY;*out=decision;return PLF_OK;}
  decision.rule_id=best->rule_id;decision.action_code=best->action_code;
  decision.explanation_code=best->explanation_code;
  decision.required_cost_minor_units=best->max_cost_minor_units;
  decision.status=(best->required_capabilities&caps)!=best->required_capabilities?
      PFEO_DECISION_DENY:
      best->max_cost_minor_units>budget?PFEO_DECISION_REQUIRE_APPROVAL:
      PFEO_DECISION_ALLOW;
  *out=decision;return PLF_OK;
 });
}
const pfeo_api_v1 api{sizeof(pfeo_api_v1),PFEO_ABI_MAJOR,PFEO_ABI_MINOR,
 create,destroy,add,next,ack,reject,register_policy,decide};
}
extern "C" const pfeo_api_v1* pfeo_get_api(uint32_t a,uint32_t b){
 return a==PFEO_ABI_MAJOR&&b<=PFEO_ABI_MINOR?&api:nullptr;
}
