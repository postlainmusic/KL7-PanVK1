#include "services/identity/postlain_identity.h"
#include <cstdint>
namespace {
constexpr uint64_t DAY=86400, SKEW=300, MAX_TIME=4102444800ULL;
uint64_t big_endian(const uint8_t* p) noexcept {
  uint64_t v=0;
  for(int i=0;i<8;++i) v=(v<<8)|p[i];
  return v;
}
uint32_t days(uint8_t tier) noexcept {
  switch(tier) {
    case PLI_FREE: return 7;
    case PLI_PLUS: return 15;
    case PLI_PRO: return 30;
    case PLI_ELITE: return 60;
    case PLI_LIFETIME: return 365;
    default: return 0;
  }
}
}
extern "C" pli_status pli_evaluate_lease_v1(const pli_request_v1* r, pli_verify_fn verify,
  void* verifier_context, pli_decision_v1* out) {
  if(!r||!out||r->struct_size!=sizeof(*r)||out->struct_size!=sizeof(*out)) return PLI_ARGUMENT;
  *out={};out->struct_size=sizeof(*out);
  if(!r->payload||r->payload_size!=PLI_WIRE_BYTES||!r->signature||
     r->signature_size==0||r->signature_size>1024||!r->expected_device_hash||
     r->expected_platform<PLI_ANDROID||r->expected_platform>PLI_LINUX||
     r->now_utc>MAX_TIME||r->local_highwater_utc>MAX_TIME) return PLI_ARGUMENT;
  if(!verify||verify(r->payload,r->payload_size,r->signature,r->signature_size,verifier_context)!=1)
    return PLI_UNVERIFIED;
  const auto* b=r->payload;
  if(b[0]!='P'||b[1]!='L'||b[2]!='1'||days(b[3])==0||b[4]<PLI_ANDROID||b[4]>PLI_LINUX)
    return PLI_INVALID;
  const uint64_t issued=big_endian(b+5), synced=big_endian(b+13), paid=big_endian(b+21);
  if(issued>MAX_TIME||synced>MAX_TIME||paid>MAX_TIME||issued>synced||
     (b[3]>=PLI_PLUS&&b[3]<=PLI_ELITE ? paid<=synced : paid!=0)) return PLI_INVALID;
  if(b[4]!=r->expected_platform) return PLI_WRONG_DEVICE;
  unsigned mismatch=0;
  for(int i=0;i<32;++i) mismatch|=static_cast<unsigned>(b[29+i]^r->expected_device_hash[i]);
  if(mismatch) return PLI_WRONG_DEVICE;
  if(r->local_highwater_utc>r->now_utc+SKEW||issued>r->now_utc+SKEW||
     synced>r->now_utc+SKEW) return PLI_CLOCK_ROLLBACK;
  if(paid&&r->now_utc>=paid) return PLI_PAID_EXPIRED;
  uint64_t until=synced+static_cast<uint64_t>(days(b[3]))*DAY;
  if(paid&&paid<until)until=paid;
  if(r->now_utc>=until) return PLI_REFRESH_REQUIRED;
  out->tier=b[3];out->platform=b[4];
  out->valid_until_utc=until;out->paid_until_utc=paid;out->remaining_seconds=until-r->now_utc;
  return PLI_OK;
}
