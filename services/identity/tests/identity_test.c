#include "services/identity/postlain_identity.h"
#include <assert.h>
#include <stdio.h>
#include <string.h>
static uint8_t wire[PLI_WIRE_BYTES], device[32], signature[]={0xa5};
static void be(uint8_t* dest,uint64_t val) {for(int i=7;i>=0;--i){dest[i]=(uint8_t)val;val>>=8;}}
/* Fake verifier is TEST-ONLY and does not authenticate real payloads. */
static int test_verify(const uint8_t* p,size_t n,const uint8_t* s,size_t sn,void* ctx){
  (void)ctx;return p!=0&&n==PLI_WIRE_BYTES&&sn==1&&s[0]==0xa5;
}
static void make(uint8_t tier,uint64_t paid) {
  memset(wire,0,sizeof(wire));memset(device,0x31,sizeof(device));
  wire[0]='P';wire[1]='L';wire[2]='1';wire[3]=tier;wire[4]=PLI_ANDROID;
  be(wire+5,1750000000ULL);be(wire+13,1750000100ULL);be(wire+21,paid);
  memcpy(wire+29,device,32);
}
static pli_status check(uint64_t now,uint64_t high,uint32_t platform,pli_verify_fn verify) {
  pli_request_v1 req={0};pli_decision_v1 out={0};
  req.struct_size=sizeof(req);req.payload=wire;req.payload_size=sizeof(wire);
  req.signature=signature;req.signature_size=sizeof(signature);
  req.expected_device_hash=device;req.expected_platform=platform;
  req.now_utc=now;req.local_highwater_utc=high;out.struct_size=sizeof(out);
  return pli_evaluate_lease_v1(&req,verify,0,&out);
}
int main(void) {
  const uint64_t s=1750000100ULL;
  const uint8_t tiers[]={PLI_FREE,PLI_PLUS,PLI_PRO,PLI_ELITE,PLI_LIFETIME};
  const uint32_t duration[]={7,15,30,60,365};
  for(int i=0;i<5;++i) {
    make(tiers[i],tiers[i]==PLI_FREE||tiers[i]==PLI_LIFETIME?0:1753000000ULL);
    assert(check(s+(duration[i]-1)*86400ULL,s,PLI_ANDROID,test_verify)==PLI_OK);
    assert(check(s+duration[i]*86400ULL,s,PLI_ANDROID,test_verify)==PLI_REFRESH_REQUIRED);
    assert(check(s,s,PLI_ANDROID,0)==PLI_UNVERIFIED);
    assert(check(s,s,PLI_WINDOWS,test_verify)==PLI_WRONG_DEVICE);
    wire[29]^=1;assert(check(s,s,PLI_ANDROID,test_verify)==PLI_WRONG_DEVICE);wire[29]^=1;
    assert(check(s,s+86400,PLI_ANDROID,test_verify)==PLI_CLOCK_ROLLBACK);
  }
  make(PLI_PRO,1753000000ULL);assert(check(1753000000ULL,s,PLI_ANDROID,test_verify)==PLI_PAID_EXPIRED);
  wire[0]='X';assert(check(s,s,PLI_ANDROID,test_verify)==PLI_INVALID);
  make(PLI_FREE,0);wire[3]=99;assert(check(s,s,PLI_ANDROID,test_verify)==PLI_INVALID);
  puts("POSTLAIN offline identity policy host test PASS");return 0;
}
