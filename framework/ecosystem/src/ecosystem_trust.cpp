#include "framework/ecosystem/abi/postlain_ecosystem_trust.h"
#include <atomic>
#include <cstring>
#include <new>
#include <utility>
struct pfet_trust {
 std::atomic_flag gate=ATOMIC_FLAG_INIT;
 pfet_provider provider{};
 char subject[PFE_MAX_KEY+1]{};
 uint32_t subject_length=0,tier=PFET_TIER_FREE;
 uint64_t expiry=0,revision=0,last_now=0;
 bool authenticated=false,revoked=false;
};
namespace {
template<typename F> plf_status guarded(pfet_trust* t,F&& fn) noexcept {
 if(!t)return PLF_INVALID_ARGUMENT;
 if(t->gate.test_and_set(std::memory_order_acquire))return PLF_INVALID_STATE;
 plf_status result=PLF_INTERNAL_ERROR;try{result=std::forward<F>(fn)();}
 catch(...){result=PLF_INTERNAL_ERROR;}
 t->gate.clear(std::memory_order_release);return result;
}
bool valid(plf_string_view s) noexcept {
 if(!s.data||!s.size||s.size>PFE_MAX_KEY)return false;
 for(size_t i=0;i<s.size;++i){
  unsigned char c=static_cast<unsigned char>(s.data[i]);
  if(!((c>='a'&&c<='z')||(c>='A'&&c<='Z')||
       (c>='0'&&c<='9')||c=='.'||c=='_'||c=='-'))return false;
 }
 return true;
}
plf_status create(const pfet_provider* p,pfet_trust** out) noexcept {
 if(!out)return PLF_INVALID_ARGUMENT;
 *out=nullptr;
 if(!p||p->struct_size!=sizeof(*p)||p->flags||!p->verify||
    !p->seal||!p->open)return PLF_INVALID_ARGUMENT;
 auto* t=new(std::nothrow)pfet_trust();
 if(!t)return PLF_OUT_OF_MEMORY;
 t->provider=*p;
 *out=t;return PLF_OK;
}
plf_status destroy(pfet_trust** out) noexcept {
 if(!out||!*out)return PLF_INVALID_ARGUMENT;
 auto* t=*out;
 if(t->gate.test_and_set(std::memory_order_acquire))return PLF_INVALID_STATE;
 std::memset(t->subject,0,sizeof(t->subject));delete t;*out=nullptr;return PLF_OK;
}
plf_status accept(pfet_trust* t,const uint8_t* blob,size_t n,
                  uint32_t kind,uint64_t now) noexcept {
 return guarded(t,[&]() -> plf_status {
  if(!blob||!n||n>65536||!now||now<t->last_now||
     kind<PFET_KIND_SESSION||kind>PFET_KIND_DEVICE_LEASE)
     return PLF_INVALID_ARGUMENT;
  pfet_verified v{};v.struct_size=sizeof(v);
  const auto s=t->provider.verify(t->provider.user,blob,n,kind,&v);
  if(s!=PLF_OK)return s;
  if(v.struct_size!=sizeof(v)||v.kind!=kind||v.reserved||
     v.server_verified!=1||!valid(v.subject)||v.issued_ns>now||
     v.expires_ns<=now||!v.revision||v.tier>PFET_TIER_LIFETIME)
      return PLF_INCOMPATIBLE_SCHEMA;
  if(t->authenticated&&t->subject_length &&
     (t->subject_length!=v.subject.size||
      std::memcmp(t->subject,v.subject.data,v.subject.size)))
      return PLF_INVALID_STATE;
  if(v.revision<t->revision||t->revoked)return PLF_INVALID_STATE;
  if(kind==PFET_KIND_SESSION){
    t->authenticated=true;
    t->subject_length=static_cast<uint32_t>(v.subject.size);
    std::memcpy(t->subject,v.subject.data,v.subject.size);
  } else {
    if(!t->authenticated||!t->subject_length)return PLF_INVALID_STATE;
    t->tier=v.tier;t->expiry=v.expires_ns;
  }
  t->revision=v.revision;t->last_now=now;return PLF_OK;
 });
}
plf_status revoke(pfet_trust* t,uint64_t revision) noexcept {
 return guarded(t,[&]() -> plf_status {
  /* Server-supplied monotonic revocation revision, not a local permission
   * to clear a previously established remote revocation. */
  if(!revision||revision<t->revision)return PLF_INVALID_ARGUMENT;
  t->revision=revision;t->revoked=true;t->authenticated=false;
  t->expiry=0;t->tier=PFET_TIER_FREE;
  std::memset(t->subject,0,sizeof(t->subject));t->subject_length=0;
  return PLF_OK;
 });
}
plf_status identity(pfet_trust* t,uint64_t now,pfet_identity* out) noexcept {
 return guarded(t,[&]() -> plf_status {
  if(!out||out->struct_size!=sizeof(*out)||now<t->last_now)return PLF_INVALID_ARGUMENT;
  pfet_identity v{};v.struct_size=sizeof(v);
  v.authenticated=t->authenticated&&!t->revoked?1u:0u;
  v.tier=now<t->expiry&&v.authenticated?t->tier:static_cast<uint32_t>(PFET_TIER_FREE);
  v.expires_ns=t->expiry;v.revision=t->revision;
  std::memcpy(v.subject,t->subject,sizeof(v.subject));
  *out=v;return PLF_OK;
 });
}
plf_status offline(pfet_trust* t,uint64_t now,uint32_t* out) noexcept {
 return guarded(t,[&]() -> plf_status {
  if(!out||now<t->last_now)return PLF_INVALID_ARGUMENT;
  *out=t->authenticated&&!t->revoked&&now<t->expiry?1u:0u;
  return PLF_OK;
 });
}
plf_status seal(pfet_trust* t,const uint8_t* src,size_t n,uint8_t* out,
                size_t cap,size_t* written) noexcept {
 return guarded(t,[&]() -> plf_status {
  if((n&&!src)||!out||!written||n>65536)return PLF_INVALID_ARGUMENT;
  return t->provider.seal(t->provider.user,src,n,out,cap,written);
 });
}
plf_status open(pfet_trust* t,const uint8_t* src,size_t n,uint8_t* out,
                size_t cap,size_t* written) noexcept {
 return guarded(t,[&]() -> plf_status {
  if(!src||!n||!out||!written||n>65536)return PLF_INVALID_ARGUMENT;
  return t->provider.open(t->provider.user,src,n,out,cap,written);
 });
}
plf_status merge(pfet_trust* t,const pfet_sync_change* change,
                 pfet_sync_result* out) noexcept {
 return guarded(t,[&]() -> plf_status {
  if(!change||change->struct_size!=sizeof(*change)||
     !out||out->struct_size!=sizeof(*out)||
     !change->id||change->flags||
     (change->operation!=PFET_SYNC_UPSERT&&
      change->operation!=PFET_SYNC_DELETE))return PLF_INVALID_ARGUMENT;
  pfet_sync_result result{};
  result.struct_size=sizeof(result);result.id=change->id;
  const uint64_t remote=change->remote_revision;
  if(change->base_revision!=remote) {
   result.status=PFET_SYNC_CONFLICT;result.revision=remote;
  } else if(change->local_revision<change->base_revision) {
   result.status=PFET_SYNC_REJECTED;result.revision=remote;
  } else {
   result.status=PFET_SYNC_APPLIED;result.revision=change->local_revision;
  }
  *out=result;return PLF_OK;
 });
}
const pfet_api_v1 api{sizeof(pfet_api_v1),PFET_ABI_MAJOR,PFET_ABI_MINOR,
 create,destroy,accept,revoke,identity,offline,seal,open,merge};
}
extern "C" const pfet_api_v1* pfet_get_api(uint32_t a,uint32_t b){
 return a==PFET_ABI_MAJOR&&b<=PFET_ABI_MINOR?&api:nullptr;
}
