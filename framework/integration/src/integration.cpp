#include "framework/integration/abi/postlain_integration.h"
#include <array>
#include <atomic>
#include <cstring>
#include <new>
struct pfix_gateway {
 std::atomic_flag gate=ATOMIC_FLAG_INIT;
 std::array<pfix_service,PFIX_MAX_SERVICES> services{};
 pfa_application* app=nullptr;
 const pfa_api_v1* api=nullptr;
 uint32_t identity_provider=0, identity_flow=0, audience_size=0;
 uint64_t identity_capabilities=0;
 char audience[128]{};
};
namespace {
template<typename F> plf_status guarded(pfix_gateway* g,F&& f) noexcept {
 if(!g)return PLF_INVALID_ARGUMENT;
 if(g->gate.test_and_set(std::memory_order_acquire))return PLF_INVALID_STATE;
 plf_status r=PLF_INTERNAL_ERROR;try{r=f();}catch(...){r=PLF_INTERNAL_ERROR;}
 g->gate.clear(std::memory_order_release);return r;
}
plf_status create(pfa_application* a,pfix_gateway** out) noexcept {
 if(!out)return PLF_INVALID_ARGUMENT;
 *out=nullptr;
 if(!a)return PLF_INVALID_ARGUMENT;
 const auto* api=pfa_get_api(PFA_ABI_MAJOR,PFA_ABI_MINOR);
 if(!api||api->struct_size<sizeof(pfa_api_v1))return PLF_INCOMPATIBLE_SERVICE;
 auto* g=new(std::nothrow)pfix_gateway();if(!g)return PLF_OUT_OF_MEMORY;
 g->app=a;g->api=api;*out=g;return PLF_OK;
}
plf_status destroy(pfix_gateway** out) noexcept {
 if(!out||!*out)return PLF_INVALID_ARGUMENT;
 auto* g=*out;if(g->gate.test_and_set(std::memory_order_acquire))return PLF_INVALID_STATE;
 delete g;*out=nullptr;return PLF_OK;
}
plf_status register_service(pfix_gateway* g,const pfix_service* svc) noexcept {
 return guarded(g,[&]() -> plf_status {
  if(!svc||svc->struct_size!=sizeof(*svc)||svc->flags||!svc->id||!svc->invoke)
   return PLF_INVALID_ARGUMENT;
  for(const auto& e:g->services)if(e.id==svc->id)return PLF_ALREADY_EXISTS;
  for(auto& e:g->services)if(!e.id){e=*svc;return PLF_OK;}
  return PLF_QUEUE_FULL;
 });
}
plf_status unregister_service(pfix_gateway* g,uint64_t id) noexcept {
 return guarded(g,[&]() -> plf_status {
  if(!id)return PLF_INVALID_ARGUMENT;
  for(auto& e:g->services)if(e.id==id){e={};return PLF_OK;}
  return PLF_NOT_FOUND;
 });
}
plf_status invoke(pfix_gateway* g,uint64_t id,const uint8_t* req,size_t n,
                  uint8_t* response,size_t capacity,size_t* written) noexcept {
 return guarded(g,[&]() -> plf_status {
  if(!id||n>65536||(n&&!req)||!written||(capacity&&!response))
   return PLF_INVALID_ARGUMENT;
  for(const auto& e:g->services)if(e.id==id){
   plp_feature_result feature{};feature.struct_size=sizeof(feature);
   auto s=g->api->assess(g->app,e.required_capabilities,&feature);
   if(s!=PLF_OK)return s;
   if(feature.state!=PLP_FEATURE_AVAILABLE)return PLF_INVALID_STATE;
   *written=0;s=e.invoke(e.user,req,n,response,capacity,written);
   if(*written>capacity)return PLF_INCOMPATIBLE_SCHEMA;
   return s;
  }
  return PLF_NOT_FOUND;
 });
}
plf_status identity_register(pfix_gateway* g,const pfix_identity_contract* c) noexcept {
 return guarded(g,[&]() -> plf_status {
  if(!c||c->struct_size!=sizeof(*c)||c->reserved||
     c->provider!=PFIX_IDENTITY_GOOGLE||
     c->flow!=PFIX_IDENTITY_FLOW_NATIVE_CREDENTIAL||
     !c->audience.data||!c->audience.size||c->audience.size>127)
       return PLF_INVALID_ARGUMENT;
  if(g->identity_provider)return PLF_ALREADY_EXISTS;
  for(size_t i=0;i<c->audience.size;++i){
    const unsigned char v=static_cast<unsigned char>(c->audience.data[i]);
    if(v<33||v>126)return PLF_INVALID_ARGUMENT;
  }
  std::memcpy(g->audience,c->audience.data,c->audience.size);
  g->audience_size=static_cast<uint32_t>(c->audience.size);
  g->identity_capabilities=c->required_capabilities;
  g->identity_provider=c->provider;g->identity_flow=c->flow;
  return PLF_OK;
 });
}
plf_status identity_state(pfix_gateway* g,pfix_identity_result* out) noexcept {
 return guarded(g,[&]() -> plf_status {
  if(!out||out->struct_size!=sizeof(*out))return PLF_INVALID_ARGUMENT;
  pfix_identity_result result{};
  result.struct_size=sizeof(result);
  if(!g->identity_provider){result.state=PFIX_IDENTITY_UNCONFIGURED;*out=result;return PLF_OK;}
  plp_feature_result feature{};feature.struct_size=sizeof(feature);
  auto status=g->api->assess(g->app,g->identity_capabilities,&feature);
  if(status!=PLF_OK)return status;
  result.state=feature.state==PLP_FEATURE_AVAILABLE?
    PFIX_IDENTITY_READY:feature.state==PLP_FEATURE_RESTRICTED?
    PFIX_IDENTITY_RESTRICTED:PFIX_IDENTITY_UNAVAILABLE;
  *out=result;return PLF_OK;
 });
}
const pfix_api_v1 api{sizeof(pfix_api_v1),PFIX_ABI_MAJOR,PFIX_ABI_MINOR,
 create,destroy,register_service,unregister_service,invoke,
 identity_register,identity_state};
}
extern "C" const pfix_api_v1* pfix_get_api(uint32_t a,uint32_t b){
 return a==PFIX_ABI_MAJOR&&b<=PFIX_ABI_MINOR?&api:nullptr;
}
