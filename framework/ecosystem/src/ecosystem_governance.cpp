#include "framework/ecosystem/abi/postlain_ecosystem_governance.h"
#include <array>
#include <atomic>
#include <limits>
#include <new>
#include <utility>
struct pfeg_governance {
 std::atomic_flag gate=ATOMIC_FLAG_INIT;
 std::array<pfeg_payment,PFEG_MAX_LEDGER> ledger{};
 std::array<pfeg_management_action,PFEG_MAX_REQUESTS> requests{};
 std::array<pfeg_management_audit,PFEG_MAX_EVENTS> events{};
 uint32_t entries=0,request_count=0,event_count=0;
 uint64_t event_seq=0;
 int64_t balance=0;
};
namespace {
template<typename F> plf_status with(pfeg_governance* x,F&& fn) noexcept {
 if(!x)return PLF_INVALID_ARGUMENT;
 if(x->gate.test_and_set(std::memory_order_acquire))return PLF_INVALID_STATE;
 plf_status r=PLF_INTERNAL_ERROR;try{r=std::forward<F>(fn)();}
 catch(...){r=PLF_INTERNAL_ERROR;}
 x->gate.clear(std::memory_order_release);return r;
}
plf_status create(pfeg_governance** out) noexcept {
 if(!out)return PLF_INVALID_ARGUMENT;
 *out=new(std::nothrow)pfeg_governance();
 return *out?PLF_OK:PLF_OUT_OF_MEMORY;
}
plf_status destroy(pfeg_governance** out) noexcept {
 if(!out||!*out)return PLF_INVALID_ARGUMENT;
 auto* x=*out;if(x->gate.test_and_set(std::memory_order_acquire))
  return PLF_INVALID_STATE;
 delete x;*out=nullptr;return PLF_OK;
}
plf_status ledger_apply(pfeg_governance* x,const pfeg_payment* p) noexcept {
 return with(x,[&]() -> plf_status {
  if(!p||p->struct_size!=sizeof(*p)||!p->id||!p->subject_id||
     !p->product_id||p->flags||p->environment!=PFEG_SANDBOX||
     p->provider_approved!=1||!p->currency_code||
     p->kind<PFEG_CHARGE||p->kind>PFEG_REWARD||
     !p->minor_units||p->minor_units==INT64_MIN)return PLF_INVALID_ARGUMENT;
  if(x->entries==PFEG_MAX_LEDGER)return PLF_QUEUE_FULL;
  for(uint32_t i=0;i<x->entries;++i)
   if(x->ledger[i].id==p->id)return PLF_ALREADY_EXISTS;
  int64_t signed_amount=p->minor_units;
  if(p->kind==PFEG_REFUND){
   if(!p->reference_id||p->minor_units>0)return PLF_INVALID_ARGUMENT;
   bool charge=false;
   uint64_t remaining=0;
   for(uint32_t i=0;i<x->entries;++i){
    const auto& old=x->ledger[i];
    if(old.id==p->reference_id && old.kind==PFEG_CHARGE &&
       old.subject_id==p->subject_id &&
       old.product_id==p->product_id &&
       old.currency_code==p->currency_code) {
      charge=true;
      remaining=static_cast<uint64_t>(old.minor_units);
      break;
    }
   }
   if(!charge)return PLF_NOT_FOUND;
   // Each sandbox refund consumes the original charge once, preventing
   // multiple partial refunds from cumulatively exceeding the charge.
   for(uint32_t i=0;i<x->entries;++i){
    const auto& old=x->ledger[i];
    if(old.kind==PFEG_REFUND && old.reference_id==p->reference_id &&
       old.subject_id==p->subject_id &&
       old.product_id==p->product_id &&
       old.currency_code==p->currency_code) {
      const uint64_t prior=static_cast<uint64_t>(-old.minor_units);
      if(prior>remaining)return PLF_INVALID_STATE;
      remaining-=prior;
    }
   }
   if(static_cast<uint64_t>(-p->minor_units)>remaining)
     return PLF_INVALID_STATE;
  } else if(p->minor_units<0)return PLF_INVALID_ARGUMENT;
  if((signed_amount>0&&x->balance>INT64_MAX-signed_amount)||
     (signed_amount<0&&x->balance<INT64_MIN-signed_amount))
     return PLF_INVALID_STATE;
  x->ledger[x->entries++]=*p;x->balance+=signed_amount;
  return PLF_OK;
 });
}
plf_status ledger_snapshot(pfeg_governance* x,pfeg_ledger_result* out) noexcept {
 return with(x,[&]() -> plf_status {
  if(!out||out->struct_size!=sizeof(*out))return PLF_INVALID_ARGUMENT;
  *out={sizeof(*out),PFEG_SANDBOX,x->entries,0,x->balance,
        x->entries?x->ledger[x->entries-1].id:0};
  return PLF_OK;
 });
}
pfeg_management_action* find(pfeg_governance* x,uint64_t id) noexcept {
 for(auto& a:x->requests)if(a.id==id)return &a;
 return nullptr;
}
void record(pfeg_governance* x,const pfeg_management_action& action,
            uint64_t actor,uint32_t roles,uint64_t now,uint32_t decision) noexcept {
 auto& e=x->events[(x->event_seq++)%PFEG_MAX_EVENTS];
 e={sizeof(e),action.operation,decision,roles,action.id,actor,now};
 if(x->event_count<PFEG_MAX_EVENTS)++x->event_count;
}
plf_status request(pfeg_governance* x,const pfeg_management_action* a) noexcept {
 return with(x,[&]() -> plf_status {
  if(!a||a->struct_size!=sizeof(*a)||!a->id||!a->subject_id||
     !a->operation||a->flags||a->approved||!a->required_roles||
     !a->expires_ns||a->expires_ns<=a->created_ns)return PLF_INVALID_ARGUMENT;
  if(find(x,a->id))return PLF_ALREADY_EXISTS;
  for(auto& slot:x->requests)if(!slot.id){
   slot=*a;++x->request_count;return PLF_OK;
  }
  return PLF_QUEUE_FULL;
 });
}
plf_status approve(pfeg_governance* x,uint64_t id,uint64_t actor,
                    uint32_t actual_roles,uint64_t now) noexcept {
 return with(x,[&]() -> plf_status {
  auto* a=find(x,id);
  if(!a||!actor)return PLF_NOT_FOUND;
  if(now<a->created_ns||now>=a->expires_ns||a->approved ||
     (actual_roles&a->required_roles)!=a->required_roles)
     return PLF_INVALID_STATE;
  /* These roles MUST be sourced from independently verified server identity;
   * never promote client local masks into actual administration. */
  a->approved=1;record(x,*a,actor,actual_roles,now,1);return PLF_OK;
 });
}
plf_status check(pfeg_governance* x,uint64_t id,uint32_t needed,
                 uint64_t now) noexcept {
 return with(x,[&]() -> plf_status {
  const auto* a=find(x,id);
  if(!a)return PLF_NOT_FOUND;
  if(!a->approved||now>=a->expires_ns||
     (a->required_roles&needed)!=needed)return PLF_INVALID_STATE;
  return PLF_OK;
 });
}
plf_status read_audit(pfeg_governance* x,uint64_t ordinal,
                      pfeg_management_audit* out) noexcept {
 return with(x,[&]() -> plf_status {
  if(!out||out->struct_size!=sizeof(*out)||!ordinal||
     ordinal>x->event_seq||
     x->event_seq-ordinal>=x->event_count)return PLF_NOT_FOUND;
  *out=x->events[(ordinal-1)%PFEG_MAX_EVENTS];return PLF_OK;
 });
}
const pfeg_api_v1 api{sizeof(pfeg_api_v1),PFEG_ABI_MAJOR,PFEG_ABI_MINOR,
 create,destroy,ledger_apply,ledger_snapshot,request,approve,check,read_audit};
}
extern "C" const pfeg_api_v1* pfeg_get_api(uint32_t a,uint32_t b){
 return a==PFEG_ABI_MAJOR&&b<=PFEG_ABI_MINOR?&api:nullptr;
}
