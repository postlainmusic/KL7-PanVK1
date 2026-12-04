#include "framework/developer/abi/postlain_developer.h"
#include <array>
#include <atomic>
#include <algorithm>
#include <cstring>
#include <new>
#include <utility>

struct pfdv_metrics {
 std::atomic_flag gate=ATOMIC_FLAG_INIT;
 std::array<uint64_t,PFDV_MAX_SAMPLES> durations{};
 uint32_t count=0,cursor=0,failures=0;
 uint64_t sequence=0,peak=0;
};
struct pfdv_builder {
 std::atomic_flag gate=ATOMIC_FLAG_INIT;
 std::array<pfu_element,PFDV_MAX_BUILDERS> nodes{};
 std::array<std::array<char,96>,PFDV_MAX_BUILDERS> labels{};
 uint32_t count=0;
};
namespace {
template<typename T,typename F> plf_status guarded(T* obj,F&& fn) noexcept {
 if(!obj)return PLF_INVALID_ARGUMENT;
 if(obj->gate.test_and_set(std::memory_order_acquire))return PLF_INVALID_STATE;
 plf_status r=PLF_INTERNAL_ERROR;
 try{r=std::forward<F>(fn)();}catch(const std::bad_alloc&){r=PLF_OUT_OF_MEMORY;}
 catch(...){r=PLF_INTERNAL_ERROR;}
 obj->gate.clear(std::memory_order_release);return r;
}
plf_status metrics_create(pfdv_metrics** out) noexcept {
 if(!out)return PLF_INVALID_ARGUMENT;
 *out=new(std::nothrow)pfdv_metrics();
 return *out?PLF_OK:PLF_OUT_OF_MEMORY;
}
plf_status metrics_destroy(pfdv_metrics** out) noexcept {
 if(!out||!*out)return PLF_INVALID_ARGUMENT;
 auto* m=*out;
 if(m->gate.test_and_set(std::memory_order_acquire))return PLF_INVALID_STATE;
 delete m;*out=nullptr;return PLF_OK;
}
plf_status sample(pfdv_metrics* m,const pfdv_sample* s) noexcept {
 return guarded(m,[&]() -> plf_status {
  if(!s||s->struct_size!=sizeof(*s)||s->reserved||
     !s->subsystem||s->flags>1||s->completed_ns<s->started_ns)
    return PLF_INVALID_ARGUMENT;
  if(m->sequence==UINT64_MAX)return PLF_INVALID_STATE;
  if(s->flags)++m->failures;
  m->durations[m->cursor]=s->completed_ns-s->started_ns;
  m->cursor=(m->cursor+1)%PFDV_MAX_SAMPLES;
  if(m->count<PFDV_MAX_SAMPLES)++m->count;
  if(s->owned_bytes>m->peak)m->peak=s->owned_bytes;
  ++m->sequence;
  return PLF_OK;
 });
}
plf_status metrics_snapshot(pfdv_metrics* m,pfdv_stats* out) noexcept {
 return guarded(m,[&]() -> plf_status {
  if(!out||out->struct_size!=sizeof(*out))return PLF_INVALID_ARGUMENT;
  pfdv_stats value{};value.struct_size=sizeof(value);
  value.samples=m->count;value.failed_samples=m->failures;
  value.owned_bytes_peak=m->peak;value.sequence=m->sequence;
  if(m->count){
   auto values=m->durations;
   std::sort(values.begin(),values.begin()+m->count);
   const auto idx=[&](uint32_t pct)->size_t{
     return (static_cast<size_t>(m->count-1)*pct+99)/100;
   };
   value.minimum_ns=values[0];
   value.p50_ns=values[idx(50)];value.p95_ns=values[idx(95)];
   value.p99_ns=values[idx(99)];value.maximum_ns=values[m->count-1];
  }
  *out=value;return PLF_OK;
 });
}
plf_status builder_create(pfdv_builder** out) noexcept {
 if(!out)return PLF_INVALID_ARGUMENT;
 *out=new(std::nothrow)pfdv_builder();
 return *out?PLF_OK:PLF_OUT_OF_MEMORY;
}
plf_status builder_destroy(pfdv_builder** out) noexcept {
 if(!out||!*out)return PLF_INVALID_ARGUMENT;
 auto* b=*out;
 if(b->gate.test_and_set(std::memory_order_acquire))return PLF_INVALID_STATE;
 delete b;*out=nullptr;return PLF_OK;
}
plf_status builder_add(pfdv_builder* b,const pfu_element* element) noexcept {
 return guarded(b,[&]() -> plf_status {
  if(!element||element->struct_size!=sizeof(*element)||!element->key||
     element->label.size>95||(element->label.size&&!element->label.data)||
     b->count==PFDV_MAX_BUILDERS)return PLF_INVALID_ARGUMENT;
  for(uint32_t i=0;i<b->count;++i)
    if(b->nodes[i].key==element->key)return PLF_ALREADY_EXISTS;
  const auto pos=b->count;
  b->nodes[pos]=*element;
  auto& text=b->labels[pos];
  text.fill(0);
  if(element->label.size)
     std::memcpy(text.data(),element->label.data,element->label.size);
  b->nodes[pos].label={text.data(),element->label.size};
  ++b->count;
  return PLF_OK;
 });
}
plf_status builder_apply(pfdv_builder* b,pfu_session* ui) noexcept {
 return guarded(b,[&]() -> plf_status {
  if(!ui)return PLF_INVALID_ARGUMENT;
  const auto* a=pfu_get_api(PFU_ABI_MAJOR,PFU_ABI_MINOR);
  if(!a||a->struct_size<sizeof(pfu_api_v1))return PLF_INCOMPATIBLE_SERVICE;
  return a->reconcile(ui,b->nodes.data(),b->count);
 });
}
plf_status builder_clear(pfdv_builder* b) noexcept {
 return guarded(b,[&]() -> plf_status {
  b->count=0;return PLF_OK;
 });
}
plf_status accessibility_check(pfu_session* ui,const uint64_t* keys,uint32_t count,
  const pfa11y_policy* policy,pfdv_accessibility_gate* out) noexcept {
 if(!ui||!out||out->struct_size!=sizeof(*out)||
    (count&&!keys)||count>PFU_MAX_COMPONENTS||out->required_nodes>count)
   return PLF_INVALID_ARGUMENT;
 const auto* a=pfu_get_api(PFU_ABI_MAJOR,PFU_ABI_MINOR);
 if(!a||a->struct_size<sizeof(pfu_api_v1))return PLF_INCOMPATIBLE_SERVICE;
 pfdv_accessibility_gate result=*out;
 result.observed_nodes=0;result.passed=0;result.failed=0;result.unmeasured=0;
 for(uint32_t i=0;i<count;++i){
  pxc_accessibility item{};item.struct_size=sizeof(item);
  const auto status=a->accessibility(ui,keys[i],&item);
  if(status!=PLF_OK){++result.unmeasured;continue;}
  ++result.observed_nodes;
  size_t name_len=0;
  while(name_len<sizeof(item.name)&&item.name[name_len])++name_len;
  const bool expected_focus=i<result.focusable_nodes;
  const bool okay=name_len>=result.min_name_bytes &&
       (!expected_focus||item.focusable);
  if(okay)++result.passed;else ++result.failed;
 }
 if(result.observed_nodes<result.required_nodes)
   result.unmeasured+=result.required_nodes-result.observed_nodes;
 if(result.contrast_required||result.reduce_motion_required) {
  if(!policy||policy->struct_size!=sizeof(*policy))result.unmeasured+=2;
  else {
   if(result.contrast_required) {
    if(policy->high_contrast)++result.passed;else ++result.failed;
   }
   if(result.reduce_motion_required) {
    if(policy->reduce_motion)++result.passed;else ++result.failed;
   }
  }
 }
 *out=result;
 return PLF_OK;
}
const pfdv_api_v1 api{
 sizeof(pfdv_api_v1),PFDV_ABI_MAJOR,PFDV_ABI_MINOR,
 metrics_create,metrics_destroy,sample,metrics_snapshot,
 builder_create,builder_destroy,builder_add,builder_apply,builder_clear,
 accessibility_check
};
}
extern "C" const pfdv_api_v1* pfdv_get_api(uint32_t a,uint32_t b){
 return a==PFDV_ABI_MAJOR&&b<=PFDV_ABI_MINOR?&api:nullptr;
}
