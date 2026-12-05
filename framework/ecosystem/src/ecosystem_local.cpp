#include "framework/ecosystem/abi/postlain_ecosystem_local.h"
#include <array>
#include <algorithm>
#include <atomic>
#include <cstring>
#include <new>
#include <utility>
struct pflx_local {
 struct item {
  pflx_content descriptor{};
  char title[PFLX_MAX_TEXT+1]{};
  char tags[PFLX_MAX_TEXT+1]{};
 };
 struct notice {
  pflx_notice_out value{};
  bool used=false;
 };
 std::atomic_flag gate=ATOMIC_FLAG_INIT;
 std::array<item,PFLX_MAX_ITEMS> items{};
 std::array<pflx_rule,PFLX_MAX_RULES> rules{};
 std::array<notice,PFLX_MAX_NOTICES> notices{};
 std::array<pflx_content_capability,64> providers{};
 uint32_t count=0,rule_count=0,notice_count=0;
 uint64_t revision=0,index_updates=0,decisions=0,suppressed=0;
};
namespace {
template<typename F> plf_status with(pflx_local* x,F&& f) noexcept {
 if(!x)return PLF_INVALID_ARGUMENT;
 if(x->gate.test_and_set(std::memory_order_acquire))return PLF_INVALID_STATE;
 plf_status r=PLF_INTERNAL_ERROR;try{r=std::forward<F>(f)();}
 catch(...){r=PLF_INTERNAL_ERROR;}
 x->gate.clear(std::memory_order_release);return r;
}
bool clean(plf_string_view value,size_t max,bool empty=false) noexcept {
 if(!value.size)return empty;
 if(!value.data||value.size>max)return false;
 for(size_t i=0;i<value.size;++i)
  if(!value.data[i]||static_cast<unsigned char>(value.data[i])<32)return false;
 return true;
}
pflx_local::item* find(pflx_local* x,uint64_t id) noexcept {
 for(auto& i:x->items)if(i.descriptor.id==id)return &i;
 return nullptr;
}
plf_status create(pflx_local** out) noexcept {
 if(!out)return PLF_INVALID_ARGUMENT;
 *out=new(std::nothrow)pflx_local();
 return *out?PLF_OK:PLF_OUT_OF_MEMORY;
}
plf_status destroy(pflx_local** out) noexcept {
 if(!out||!*out)return PLF_INVALID_ARGUMENT;
 auto* x=*out;
 if(x->gate.test_and_set(std::memory_order_acquire))return PLF_INVALID_STATE;
 delete x;*out=nullptr;return PLF_OK;
}
plf_status upsert(pflx_local* x,const pflx_content* r) noexcept {
 return with(x,[&]() -> plf_status {
  if(!r||r->struct_size!=sizeof(*r)||!r->id||
     r->kind<PFLX_KIND_GAME||r->kind>PFLX_KIND_OTHER||
     r->flags||r->available>1||!clean(r->title,PFLX_MAX_TEXT)||
     !clean(r->normalized_tags,PFLX_MAX_TEXT,true)||
     x->revision==UINT64_MAX)return PLF_INVALID_ARGUMENT;
  auto* i=find(x,r->id);
  if(!i&&x->count==PFLX_MAX_ITEMS)return PLF_QUEUE_FULL;
  if(i&&r->revision&&r->revision!=i->descriptor.revision)return PLF_INVALID_STATE;
  if(!i)for(auto& item:x->items)if(!item.descriptor.id){i=&item;break;}
  if(!i)return PLF_INTERNAL_ERROR;
  if(!i->descriptor.id)++x->count;
  std::memcpy(i->title,r->title.data,r->title.size);
  i->title[r->title.size]=0;
  if(r->normalized_tags.size)
   std::memcpy(i->tags,r->normalized_tags.data,r->normalized_tags.size);
  i->tags[r->normalized_tags.size]=0;
  i->descriptor=*r;
  i->descriptor.revision=++x->revision;
  i->descriptor.title={i->title,r->title.size};
  i->descriptor.normalized_tags={i->tags,r->normalized_tags.size};
  ++x->index_updates;return PLF_OK;
 });
}
plf_status remove(pflx_local* x,uint64_t id) noexcept {
 return with(x,[&]() -> plf_status {
  auto* item=find(x,id);if(!item)return PLF_NOT_FOUND;
  *item=pflx_local::item{};
  --x->count;++x->revision;++x->index_updates;return PLF_OK;
 });
}
plf_status lookup(pflx_local* x,uint64_t id,pflx_content* out) noexcept {
 return with(x,[&]() -> plf_status {
  if(!out||out->struct_size!=sizeof(*out))return PLF_INVALID_ARGUMENT;
  const auto* item=find(x,id);if(!item)return PLF_NOT_FOUND;
  *out=item->descriptor;return PLF_OK;
 });
}
bool contains(plf_string_view hay,plf_string_view needle) noexcept {
 if(!needle.size)return true;
 if(needle.size>hay.size)return false;
 for(size_t i=0;i+needle.size<=hay.size;++i) {
  bool match=true;
  for(size_t j=0;j<needle.size;++j){
   auto a=static_cast<unsigned char>(hay.data[i+j]);
   auto b=static_cast<unsigned char>(needle.data[j]);
   if(a>='A'&&a<='Z')a=static_cast<unsigned char>(a+32);
   if(b>='A'&&b<='Z')b=static_cast<unsigned char>(b+32);
   if(a!=b){match=false;break;}
  }
  if(match)return true;
 }
 return false;
}
plf_status search(pflx_local* x,const pflx_search_query* q,
                   pflx_search_result* out,size_t cap,size_t* required) noexcept {
 return with(x,[&]() -> plf_status {
  if(!q||q->struct_size!=sizeof(*q)||!required||
     !clean(q->term,PFLX_MAX_TEXT,true)||q->limit>PFLX_MAX_RESULTS||
     (cap&&!out))return PLF_INVALID_ARGUMENT;
  std::array<pflx_search_result,PFLX_MAX_ITEMS> found{};
  size_t count=0;
  for(const auto& item:x->items){
   const auto& d=item.descriptor;
   if(!d.id||!d.available||(!(q->kind_mask&(1u<<d.kind))&&q->kind_mask))continue;
   const bool title=contains(d.title,q->term);
   const bool tag=contains(d.normalized_tags,q->term);
   if(!title&&!tag)continue;
   found[count++]={sizeof(pflx_search_result),d.kind,d.id,
                    title?200u:100u,static_cast<uint32_t>(d.revision)};
  }
  std::sort(found.begin(),found.begin()+count,[](const auto& a,const auto& b){
   return a.relevance!=b.relevance?a.relevance>b.relevance:a.id<b.id;
  });
  const size_t offset=q->offset<count?q->offset:count;
  const size_t wanted=q->limit?std::min(static_cast<size_t>(q->limit),count-offset):count-offset;
  *required=wanted;
  if(cap<wanted)return PLF_BUFFER_TOO_SMALL;
  for(size_t i=0;i<wanted;++i)out[i]=found[offset+i];
  return PLF_OK;
 });
}
plf_status register_rule(pflx_local* x,const pflx_rule* r) noexcept {
 return with(x,[&]() -> plf_status {
  if(!r||r->struct_size!=sizeof(*r)||!r->id||!r->event_type||
     !r->action_code||r->flags||r->limit>PFLX_MAX_RULES)return PLF_INVALID_ARGUMENT;
  for(uint32_t i=0;i<x->rule_count;++i)
   if(x->rules[i].id==r->id)return PLF_ALREADY_EXISTS;
  if(x->rule_count>=PFLX_MAX_RULES)return PLF_QUEUE_FULL;
  x->rules[x->rule_count++]=*r;return PLF_OK;
 });
}
plf_status rule_decide(pflx_local* x,uint64_t event,uint64_t caps,
                       pflx_rule_decision* out) noexcept {
 return with(x,[&]() -> plf_status {
  if(!event||!out||out->struct_size!=sizeof(*out))return PLF_INVALID_ARGUMENT;
  const pflx_rule* best=nullptr;
  for(uint32_t i=0;i<x->rule_count;++i){
   const auto& r=x->rules[i];
   if(r.event_type!=event||(caps&r.required_capability)!=r.required_capability)
    continue;
   if(!best||r.priority>best->priority||
      (r.priority==best->priority&&r.id<best->id))best=&r;
  }
  if(!best)return PLF_NOT_FOUND;
  *out={sizeof(*out),PFLX_RULE_EXPLICIT,1,
        static_cast<uint32_t>(best->action_code),best->id,event};
  ++x->decisions;return PLF_OK;
 });
}
plf_status notice_schedule(pflx_local* x,const pflx_notice* n) noexcept {
 return with(x,[&]() -> plf_status {
  if(!n||n->struct_size!=sizeof(*n)||!n->id||!n->source_id||
     !clean(n->key,PFE_MAX_KEY)||n->flags||
     n->expiry_ns<=n->eligible_ns)return PLF_INVALID_ARGUMENT;
  for(const auto& q:x->notices)
   if(q.used&&q.value.id==n->id)return PLF_ALREADY_EXISTS;
  if(x->notice_count>=PFLX_MAX_NOTICES)return PLF_QUEUE_FULL;
  for(auto& q:x->notices)if(!q.used){
   q.used=true;q.value={sizeof(pflx_notice_out),n->category,n->priority,
    n->flags,n->id,n->source_id,n->eligible_ns,n->expiry_ns,{}};
   std::memcpy(q.value.key,n->key.data,n->key.size);
   ++x->notice_count;return PLF_OK;
  }
  return PLF_INTERNAL_ERROR;
 });
}
plf_status notice_cancel(pflx_local* x,uint64_t id) noexcept {
 return with(x,[&]() -> plf_status {
  for(auto& n:x->notices)if(n.used&&n.value.id==id){
   n={};--x->notice_count;++x->suppressed;return PLF_OK;
  }
  return PLF_NOT_FOUND;
 });
}
plf_status notice_next(pflx_local* x,uint64_t now,pflx_notice_out* out) noexcept {
 return with(x,[&]() -> plf_status {
  if(!out||out->struct_size!=sizeof(*out))return PLF_INVALID_ARGUMENT;
  pflx_local::notice* best=nullptr;
  for(auto& n:x->notices)if(n.used){
   if(now>=n.value.expiry_ns){n={};--x->notice_count;continue;}
   if(now<n.value.eligible_ns)continue;
   if(!best||n.value.priority>best->value.priority||
      (n.value.priority==best->value.priority&&
       n.value.eligible_ns<best->value.eligible_ns))best=&n;
  }
  if(!best)return PLF_NOT_FOUND;
  *out=best->value;*best={};--x->notice_count;return PLF_OK;
 });
}
plf_status stats(pflx_local* x,pflx_stats* out) noexcept {
 return with(x,[&]() -> plf_status {
  if(!out||out->struct_size!=sizeof(*out))return PLF_INVALID_ARGUMENT;
  *out={sizeof(*out),x->count,x->rule_count,x->notice_count,
        x->revision,x->index_updates,x->decisions,x->suppressed};
  return PLF_OK;
 });
}
plf_status provider_register(pflx_local* x,const pflx_content_capability* cap) noexcept {
 return with(x,[&]() -> plf_status {
  if(!cap||cap->struct_size!=sizeof(*cap)||!cap->provider_id||
     !cap->format_id||!cap->max_bytes||cap->supports_thumbnail>1||
     cap->requires_explicit_consent>1)return PLF_INVALID_ARGUMENT;
  for(auto& p:x->providers)if(p.provider_id==cap->provider_id &&
    p.format_id==cap->format_id)return PLF_ALREADY_EXISTS;
  for(auto& p:x->providers)if(!p.provider_id){p=*cap;return PLF_OK;}
  return PLF_QUEUE_FULL;
 });
}
plf_status provider_get(pflx_local* x,uint64_t id,pflx_content_capability* out) noexcept {
 return with(x,[&]() -> plf_status {
  if(!id||!out||out->struct_size!=sizeof(*out))return PLF_INVALID_ARGUMENT;
  for(const auto& p:x->providers)if(p.provider_id==id){*out=p;return PLF_OK;}
  return PLF_NOT_FOUND;
 });
}
plf_status accessible_search(pflx_local* x,const pflx_search_query* q,
    pflx_accessible_result* out,size_t cap,size_t* required) noexcept {
 return with(x,[&]() -> plf_status {
  if(!q||q->struct_size!=sizeof(*q)||!required||
     !clean(q->term,PFLX_MAX_TEXT,true)||(cap&&!out))return PLF_INVALID_ARGUMENT;
  std::array<pflx_accessible_result,PFLX_MAX_ITEMS> matches{};
  size_t count=0;
  for(const auto& item:x->items){
   const auto& d=item.descriptor;
   if(!d.id||!d.available||(q->kind_mask&&!(q->kind_mask&(1u<<d.kind))))
    continue;
   const bool in_title=contains(d.title,q->term);
   if(!in_title&&!contains(d.normalized_tags,q->term))continue;
   auto& r=matches[count++];
   r.struct_size=sizeof(r);r.kind=d.kind;r.id=d.id;
   r.relevance=in_title?200u:100u;r.revision=d.revision;
   r.label_bytes=static_cast<uint32_t>(d.title.size);
   std::memcpy(r.accessible_label,d.title.data,d.title.size);
  }
  std::sort(matches.begin(),matches.begin()+count,[](const auto& a,const auto& b){
   return a.relevance!=b.relevance?a.relevance>b.relevance:a.id<b.id;
  });
  const size_t begin=std::min(static_cast<size_t>(q->offset),count);
  const size_t page=std::min(static_cast<size_t>(q->limit?q->limit:static_cast<uint32_t>(PFLX_MAX_RESULTS)),
                             count-begin);
  *required=page;
  if(cap<page)return PLF_BUFFER_TOO_SMALL;
  for(size_t i=0;i<page;++i)out[i]=matches[begin+i];
  return PLF_OK;
 });
}
const pflx_api_v1 api{sizeof(pflx_api_v1),PFLX_ABI_MAJOR,PFLX_ABI_MINOR,
 create,destroy,upsert,remove,lookup,search,register_rule,rule_decide,
 notice_schedule,notice_cancel,notice_next,stats,
 provider_register,provider_get,accessible_search};
}
extern "C" const pflx_api_v1* pflx_get_api(uint32_t a,uint32_t b){
 return a==PFLX_ABI_MAJOR&&b<=PFLX_ABI_MINOR?&api:nullptr;
}
