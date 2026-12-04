#include "framework/ecosystem/abi/postlain_ecosystem_identity.h"
#include <array>
#include <atomic>
#include <cstring>
#include <new>
#include <utility>
struct pfei_identity {
 std::atomic_flag gate=ATOMIC_FLAG_INIT;
 char username[PFEI_MAX_USERNAME+1]{};
 char subject[PFE_MAX_KEY+1]{};
 size_t user_len=0,subject_len=0;
 uint64_t revision=0,audit_seq=0;
 std::array<pfei_audit,PFEI_MAX_AUDIT> audits{};
 uint32_t audit_count=0;
};
namespace {
template<typename F> plf_status with(pfei_identity* x,F&& fn) noexcept {
 if(!x)return PLF_INVALID_ARGUMENT;
 if(x->gate.test_and_set(std::memory_order_acquire))return PLF_INVALID_STATE;
 plf_status r=PLF_INTERNAL_ERROR;try{r=std::forward<F>(fn)();}
 catch(...){r=PLF_INTERNAL_ERROR;}
 x->gate.clear(std::memory_order_release);return r;
}
bool valid(plf_string_view s,size_t limit) noexcept {
 if(!s.data||s.size<3||s.size>limit)return false;
 for(size_t i=0;i<s.size;++i) {
  const unsigned char c=static_cast<unsigned char>(s.data[i]);
  if(!((c>='a'&&c<='z')||(c>='0'&&c<='9')||c=='_'))return false;
 }
 return true;
}
void record(pfei_identity* e,uint32_t op,uint32_t decision,
            uint64_t subject,uint64_t now) noexcept {
 const auto ordinal=++e->audit_seq;
 e->audits[(ordinal-1)%PFEI_MAX_AUDIT]=
   {sizeof(pfei_audit),op,decision,0,e->revision,now,subject};
 if(e->audit_count<PFEI_MAX_AUDIT)++e->audit_count;
}
plf_status create(pfei_identity** out) noexcept {
 if(!out)return PLF_INVALID_ARGUMENT;
 *out=new(std::nothrow)pfei_identity();
 return *out?PLF_OK:PLF_OUT_OF_MEMORY;
}
plf_status destroy(pfei_identity** out) noexcept {
 if(!out||!*out)return PLF_INVALID_ARGUMENT;
 auto* x=*out;if(x->gate.test_and_set(std::memory_order_acquire))
  return PLF_INVALID_STATE;
 std::memset(x->username,0,sizeof(x->username));
 std::memset(x->subject,0,sizeof(x->subject));
 delete x;*out=nullptr;return PLF_OK;
}
plf_status enroll(pfei_identity* e,const pfei_enrollment* request) noexcept {
 return with(e,[&]() -> plf_status {
  if(!request||request->struct_size!=sizeof(*request)||
     request->reserved||request->verified!=1||request->immutable!=1||
     !valid(request->username,PFEI_MAX_USERNAME)||
     !request->subject.data||!request->subject.size||
     request->subject.size>PFE_MAX_KEY||!request->server_revision)
     return PLF_INVALID_ARGUMENT;
  if(e->user_len)return PLF_ALREADY_EXISTS;
  std::memcpy(e->username,request->username.data,request->username.size);
  std::memcpy(e->subject,request->subject.data,request->subject.size);
  e->user_len=request->username.size;
  e->subject_len=request->subject.size;
  e->revision=request->server_revision;
  record(e,1,1,0,0);return PLF_OK;
 });
}
plf_status username(pfei_identity* e,char* out,size_t cap,size_t* required) noexcept {
 return with(e,[&]() -> plf_status {
  if(!required)return PLF_INVALID_ARGUMENT;
  if(!e->user_len)return PLF_NOT_FOUND;
  *required=e->user_len+1;
  if(cap<*required)return PLF_BUFFER_TOO_SMALL;
  if(!out)return PLF_INVALID_ARGUMENT;
  std::memcpy(out,e->username,*required);return PLF_OK;
 });
}
plf_status handoff(pfei_identity* e,const pfei_handoff* h,uint64_t now) noexcept {
 return with(e,[&]() -> plf_status {
  if(!h||h->struct_size!=sizeof(*h)||h->verified!=1||
     !h->source_device||!h->target_device||
     h->source_device==h->target_device||
     h->guest_mode>1||!h->platform_id||!e->user_len||
     now>=h->expires_ns||h->server_revision<e->revision)
     return PLF_INVALID_STATE;
  e->revision=h->server_revision;
  record(e,2,1,h->target_device,now);return PLF_OK;
 });
}
plf_status recover(pfei_identity* e,const pfei_recovery* r) noexcept {
 return with(e,[&]() -> plf_status {
  if(!r||r->struct_size!=sizeof(*r)||!r->kind||
     r->approved!=1||r->verified!=1||!r->subject_id||
     !e->user_len||r->server_revision<=e->revision)
     return PLF_INVALID_STATE;
  e->revision=r->server_revision;
  record(e,3,1,r->subject_id,r->occurred_ns);return PLF_OK;
 });
}
plf_status read_audit(pfei_identity* e,uint64_t ordinal,pfei_audit* out) noexcept {
 return with(e,[&]() -> plf_status {
  if(!out||out->struct_size!=sizeof(*out)||!ordinal||
     ordinal>e->audit_seq||e->audit_seq-ordinal>=e->audit_count)
     return PLF_NOT_FOUND;
  *out=e->audits[(ordinal-1)%PFEI_MAX_AUDIT];return PLF_OK;
 });
}
const pfei_api_v1 api{sizeof(pfei_api_v1),PFEI_ABI_MAJOR,PFEI_ABI_MINOR,
 create,destroy,enroll,username,handoff,recover,read_audit};
}
extern "C" const pfei_api_v1* pfei_get_api(uint32_t a,uint32_t b){
 return a==PFEI_ABI_MAJOR&&b<=PFEI_ABI_MINOR?&api:nullptr;
}
