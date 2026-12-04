#include "framework/adaptive/abi/postlain_adaptive.h"
#include <atomic>
#include <new>
struct pfaw_coordinator {
 std::atomic_flag gate=ATOMIC_FLAG_INIT;
 pfa_application* application=nullptr;
 pfr_cache* cache=nullptr;
 pxc_runtime* composer=nullptr;
 const pfa_api_v1* app=nullptr;
 const pfr_api_v1* resource=nullptr;
 const pxc_api_v1* experience=nullptr;
 uint64_t last_generation=0,observations=0,cache_bytes_after=0;
 plc_resource_budget_decision last_budget{};
};
namespace {
plf_status create(pfa_application* app,pfr_cache* cache,pxc_runtime* composer,pfaw_coordinator** out) noexcept {
 if(!out)return PLF_INVALID_ARGUMENT;
 *out=nullptr;
 if(!app)return PLF_INVALID_ARGUMENT;
 const auto* a=pfa_get_api(PFA_ABI_MAJOR,PFA_ABI_MINOR);
 const auto* r=pfr_get_api(PFR_ABI_MAJOR,PFR_ABI_MINOR);
 const auto* e=pxc_get_api(PXC_ABI_MAJOR,PXC_ABI_MINOR);
 if(!a||a->struct_size<sizeof(pfa_api_v1)||!r||r->struct_size<sizeof(pfr_api_v1)||
    !e||e->struct_size<sizeof(pxc_api_v1))return PLF_INCOMPATIBLE_SERVICE;
 auto* c=new(std::nothrow)pfaw_coordinator();
 if(!c)return PLF_OUT_OF_MEMORY;
 c->application=app;c->cache=cache;c->composer=composer;c->app=a;c->resource=r;c->experience=e;
 *out=c;return PLF_OK;
}
plf_status destroy(pfaw_coordinator** out) noexcept {
 if(!out||!*out)return PLF_INVALID_ARGUMENT;
 auto* c=*out;
 if(c->gate.test_and_set(std::memory_order_acquire))return PLF_INVALID_STATE;
 delete c;*out=nullptr;return PLF_OK;
}
plf_status evaluate(pfaw_coordinator* c,const pfaw_observation* o,pfaw_verdict* out) noexcept {
 if(!c)return PLF_INVALID_ARGUMENT;
 if(c->gate.test_and_set(std::memory_order_acquire))return PLF_INVALID_STATE;
 plf_status result=PLF_INTERNAL_ERROR;
 try {
  result=[&]() -> plf_status {
   if(!o||o->struct_size!=sizeof(*o)||o->reserved||o->has_experience>1||
      o->has_cache_budget>1||o->platform.struct_size!=sizeof(plp_resource_signal)||
      o->platform.generation<=c->last_generation||!out||out->struct_size!=sizeof(*out)||
      (o->has_experience&&o->experience.struct_size!=sizeof(pxc_telemetry))||
      (o->has_cache_budget&&!c->cache)||(o->has_experience&&!c->composer))
      return PLF_INVALID_ARGUMENT;
   plc_resource_budget_decision budget{};budget.struct_size=sizeof(budget);
   auto s=c->app->evaluate_extended(c->application,&o->platform,&budget);
   if(s!=PLF_OK)return s;
   s=c->app->apply_budget(c->application,&budget);
   if(s!=PLF_OK)return s;
   uint64_t before=0,after=0;
   if(o->has_cache_budget){
     pfr_cache_stats snapshot{};snapshot.struct_size=sizeof(snapshot);
     s=c->resource->stats(c->cache,&snapshot);if(s!=PLF_OK)return s;
     before=snapshot.owned_bytes;
     s=c->resource->budget_set(c->cache,o->cache_budget_bytes);if(s!=PLF_OK)return s;
     s=c->resource->stats(c->cache,&snapshot);if(s!=PLF_OK)return s;
     after=snapshot.owned_bytes;
   }
   if(o->has_experience){
     s=c->experience->telemetry_feed(c->composer,&o->experience);
     if(s!=PLF_OK)return s;
   }
   c->last_generation=o->platform.generation;
   ++c->observations;c->cache_bytes_after=after;c->last_budget=budget;
   *out={sizeof(*out),1,budget,before,after,o->has_experience,0};
   return PLF_OK;
  }();
 } catch(...) {result=PLF_INTERNAL_ERROR;}
 c->gate.clear(std::memory_order_release);return result;
}
plf_status device_profile(pfaw_coordinator* c,uint64_t required,
                                pfaw_device_profile* out) noexcept {
  if(!c||!out||out->struct_size!=sizeof(*out))return PLF_INVALID_ARGUMENT;
  if(c->gate.test_and_set(std::memory_order_acquire))return PLF_INVALID_STATE;
  pfaw_device_profile profile{};
  profile.struct_size=sizeof(profile);
  profile.actual.struct_size=sizeof(profile.actual);
  profile.feature.struct_size=sizeof(profile.feature);
  auto status=c->app->device_info(c->application,&profile.actual);
  if(status==PLF_OK)
    status=c->app->assess(c->application,required,&profile.feature);
  if(status==PLF_OK){profile.generation=c->last_generation;*out=profile;}
  c->gate.clear(std::memory_order_release);return status;
}
plf_status metrics(pfaw_coordinator* c,pfaw_metrics* out) noexcept {
  if(!c||!out||out->struct_size!=sizeof(*out))return PLF_INVALID_ARGUMENT;
  if(c->gate.test_and_set(std::memory_order_acquire))return PLF_INVALID_STATE;
  *out={sizeof(*out),0,c->observations,c->last_generation,
        c->cache_bytes_after,c->last_budget};
  c->gate.clear(std::memory_order_release);return PLF_OK;
}
const pfaw_api_v1 api{sizeof(pfaw_api_v1),PFAW_ABI_MAJOR,PFAW_ABI_MINOR,create,destroy,evaluate,device_profile,metrics};
}
extern "C" const pfaw_api_v1* pfaw_get_api(uint32_t a,uint32_t b){
 return a==PFAW_ABI_MAJOR&&b<=PFAW_ABI_MINOR?&api:nullptr;
}
