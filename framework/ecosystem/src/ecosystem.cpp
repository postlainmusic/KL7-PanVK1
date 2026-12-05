#include "framework/ecosystem/abi/postlain_ecosystem.h"
#include <array>
#include <atomic>
#include <cstring>
#include <memory>
#include <new>
#include <utility>

struct pfe_ecosystem {
 struct entry {
  uint32_t domain=0,visibility=0,flags=0;
  char key[PFE_MAX_KEY+1]{};
  uint32_t key_size=0;
  uint64_t revision=0,updated=0;
  std::unique_ptr<uint8_t[]> payload;
  size_t size=0;
 };
 struct task {
  pfe_action request{};
  std::unique_ptr<uint8_t[]> body;
  pfe_job state{};
  bool authorized=false;
 };
 std::atomic_flag lock=ATOMIC_FLAG_INIT;
 std::array<entry,PFE_MAX_RECORDS> records{};
 std::array<task,PFE_MAX_JOBS> tasks{};
 std::array<pfe_audit,PFE_MAX_AUDIT> audits{};
 char owner[PFE_MAX_KEY+1]{};
 uint32_t owner_len=0,record_count=0,job_count=0,audit_count=0;
 uint32_t max_records=0,max_jobs=0,max_audit=0,scopes=PFE_SCOPE_PRIVATE;
 bool consent=false,network=false;
 uint64_t revision=0,owned_bytes=0,budget=0,latest_ns=0,audit_seq=0;
};
namespace {
template<typename F> plf_status guarded(pfe_ecosystem* e,F&& fn) noexcept {
 if(!e)return PLF_INVALID_ARGUMENT;
 if(e->lock.test_and_set(std::memory_order_acquire))return PLF_INVALID_STATE;
 plf_status result=PLF_INTERNAL_ERROR;
 try{result=std::forward<F>(fn)();}
 catch(const std::bad_alloc&){result=PLF_OUT_OF_MEMORY;}
 catch(...){result=PLF_INTERNAL_ERROR;}
 e->lock.clear(std::memory_order_release);
 return result;
}
bool identifier(plf_string_view v,size_t limit) noexcept {
 if(!v.data||!v.size||v.size>limit)return false;
 for(size_t i=0;i<v.size;++i){
  const auto c=static_cast<unsigned char>(v.data[i]);
  if(!((c>='a'&&c<='z')||(c>='A'&&c<='Z')||
       (c>='0'&&c<='9')||c=='.'||c=='_'||c=='-'))return false;
 }
 return true;
}
bool domain(uint32_t d) noexcept {return d>=19&&d<=33;}
bool authorized(const pfe_ecosystem* e,uint32_t scopes,uint32_t requested) noexcept {
 return requested && (requested&scopes)==requested &&
   (e->scopes&scopes)==scopes;
}
pfe_ecosystem::entry* find(pfe_ecosystem* e,uint32_t d,plf_string_view key) noexcept {
 for(uint32_t i=0;i<e->max_records;++i){
  auto& v=e->records[i];
  if(v.domain==d&&v.key_size==key.size&&
     !std::memcmp(v.key,key.data,key.size))return &v;
 }
 return nullptr;
}
pfe_ecosystem::task* job_find(pfe_ecosystem* e,uint64_t id) noexcept {
 for(uint32_t i=0;i<e->max_jobs;++i)
  if(e->tasks[i].state.action_id==id)return &e->tasks[i];
 return nullptr;
}
void audit(pfe_ecosystem* e,uint32_t d,uint32_t op,uint32_t decision,
           uint64_t id,uint64_t now,plf_status status) noexcept {
 if(!e->max_audit)return;
 pfe_audit v{sizeof(pfe_audit),d,op,decision,id,now,++e->audit_seq,status,0};
 e->audits[(e->audit_seq-1)%e->max_audit]=v;
 if(e->audit_count<e->max_audit)++e->audit_count;
}
plf_status create(const pfe_config* c,pfe_ecosystem** out) noexcept {
 if(!out)return PLF_INVALID_ARGUMENT;
 *out=nullptr;
 if(!c||c->struct_size!=sizeof(*c)||c->flags||
    !identifier(c->owner_id,PFE_MAX_KEY)||
    !c->max_records||c->max_records>PFE_MAX_RECORDS||
    !c->max_jobs||c->max_jobs>PFE_MAX_JOBS||
    !c->max_audit||c->max_audit>PFE_MAX_AUDIT||
    !c->max_payload_bytes||
    c->max_payload_bytes>static_cast<uint64_t>(PFE_MAX_RECORDS)*PFE_MAX_PAYLOAD)
     return PLF_INVALID_ARGUMENT;
 auto* e=new(std::nothrow)pfe_ecosystem();
 if(!e)return PLF_OUT_OF_MEMORY;
 e->owner_len=static_cast<uint32_t>(c->owner_id.size);
 std::memcpy(e->owner,c->owner_id.data,c->owner_id.size);
 e->max_records=c->max_records;e->max_jobs=c->max_jobs;
 e->max_audit=c->max_audit;e->budget=c->max_payload_bytes;
 *out=e;return PLF_OK;
}
plf_status destroy(pfe_ecosystem** out) noexcept {
 if(!out||!*out)return PLF_INVALID_ARGUMENT;
 auto* e=*out;
 if(e->lock.test_and_set(std::memory_order_acquire))return PLF_INVALID_STATE;
 /* Host is responsible for persisting encrypted records where necessary. */
 delete e;*out=nullptr;return PLF_OK;
}
plf_status consent(pfe_ecosystem* e,uint32_t enabled) noexcept {
 return guarded(e,[&]() -> plf_status{
  if(enabled>1)return PLF_INVALID_ARGUMENT;
  e->consent=enabled!=0;return PLF_OK;
 });
}
plf_status network(pfe_ecosystem* e,uint32_t available) noexcept {
 return guarded(e,[&]() -> plf_status{
  if(available>1)return PLF_INVALID_ARGUMENT;
  e->network=available!=0;return PLF_OK;
 });
}
plf_status scopes(pfe_ecosystem* e,uint32_t granted) noexcept {
 return guarded(e,[&]() -> plf_status{
  /* No caller may promote to ADMIN or EXTERNAL without verified host
   * authorization. This API may only reduce default local permissions. */
  if(granted&~PFE_SCOPE_PRIVATE)return PLF_INVALID_STATE;
  e->scopes=granted;return PLF_OK;
 });
}
plf_status put(pfe_ecosystem* e,const pfe_record* rec,uint64_t expected,
               uint64_t* out) noexcept {
 return guarded(e,[&]() -> plf_status {
  if(!rec||rec->struct_size!=sizeof(*rec)||!domain(rec->domain)||
     !identifier(rec->key,PFE_MAX_KEY)||rec->owner_id.size!=e->owner_len||
     !rec->owner_id.data||
     std::memcmp(rec->owner_id.data,e->owner,e->owner_len)||
     rec->byte_count>PFE_MAX_PAYLOAD||
     (rec->byte_count&&!rec->bytes)||rec->flags||!authorized(e,rec->visibility,PFE_SCOPE_PRIVATE))
      return PLF_INVALID_ARGUMENT;
  auto* row=find(e,rec->domain,rec->key);
  if(expected==0&&row)return PLF_ALREADY_EXISTS;
  if(expected!=UINT64_MAX&&expected!=0&&(!row||row->revision!=expected))
      return PLF_INVALID_STATE;
  if(!row&&e->record_count>=e->max_records)return PLF_QUEUE_FULL;
  if(e->revision==UINT64_MAX)return PLF_INVALID_STATE;
  const uint64_t after=e->owned_bytes-(row?row->size:0)+rec->byte_count;
  if(after>e->budget)return PLF_QUEUE_FULL;
  auto data=std::unique_ptr<uint8_t[]>(new(std::nothrow)uint8_t[rec->byte_count?rec->byte_count:1]);
  if(!data)return PLF_OUT_OF_MEMORY;
  if(rec->byte_count)std::memcpy(data.get(),rec->bytes,rec->byte_count);
  if(!row)for(uint32_t i=0;i<e->max_records;++i)
   if(!e->records[i].domain){row=&e->records[i];break;}
  if(!row)return PLF_INTERNAL_ERROR;
  if(!row->domain){
   row->domain=rec->domain;row->key_size=static_cast<uint32_t>(rec->key.size);
   std::memcpy(row->key,rec->key.data,rec->key.size);++e->record_count;
  }
  row->visibility=rec->visibility;row->flags=rec->flags;
  row->updated=rec->updated_ns;row->revision=++e->revision;
  row->payload=std::move(data);row->size=rec->byte_count;
  e->owned_bytes=after;e->latest_ns=rec->updated_ns;
  if(out)*out=row->revision;
  return PLF_OK;
 });
}
plf_status erase(pfe_ecosystem* e,uint32_t d,plf_string_view key,uint64_t expected) noexcept {
 return guarded(e,[&]() -> plf_status {
  if(!domain(d)||!identifier(key,PFE_MAX_KEY))return PLF_INVALID_ARGUMENT;
  auto* rec=find(e,d,key);if(!rec)return PLF_NOT_FOUND;
  if(expected!=UINT64_MAX&&rec->revision!=expected)return PLF_INVALID_STATE;
  if(e->revision==UINT64_MAX)return PLF_INVALID_STATE;
  e->owned_bytes-=rec->size;*rec=pfe_ecosystem::entry{};
  --e->record_count;++e->revision;return PLF_OK;
 });
}
plf_status get(pfe_ecosystem* e,uint32_t d,plf_string_view key,uint32_t requested,
               uint8_t* dest,size_t capacity,size_t* required,pfe_record* metadata) noexcept {
 return guarded(e,[&]() -> plf_status {
  if(!domain(d)||!identifier(key,PFE_MAX_KEY)||!required||
     (capacity&&!dest))return PLF_INVALID_ARGUMENT;
  const auto* rec=find(e,d,key);if(!rec)return PLF_NOT_FOUND;
  if(!authorized(e,rec->visibility,requested))return PLF_INVALID_STATE;
  *required=rec->size;
  if(capacity<rec->size)return PLF_BUFFER_TOO_SMALL;
  if(rec->size)std::memcpy(dest,rec->payload.get(),rec->size);
  if(metadata){
   if(metadata->struct_size!=sizeof(*metadata))return PLF_INVALID_ARGUMENT;
   *metadata={sizeof(*metadata),rec->domain,{rec->key,rec->key_size},
              {e->owner,e->owner_len},rec->visibility,rec->flags,
              rec->revision,rec->updated,rec->payload.get(),rec->size};
  }
  return PLF_OK;
 });
}
plf_status enumerate(pfe_ecosystem* e,const pfe_query* query,
                     pfe_record_visitor visit,void* user) noexcept {
 return guarded(e,[&]() -> plf_status {
  if(!query||query->struct_size!=sizeof(*query)||!visit||
     !domain(query->domain)||query->flags||
     (query->prefix.size&&!query->prefix.data))return PLF_INVALID_ARGUMENT;
  for(uint32_t i=0;i<e->max_records;++i){
   const auto& rec=e->records[i];
   if(rec.domain!=query->domain||
      rec.key_size<query->prefix.size||
      std::memcmp(rec.key,query->prefix.data,query->prefix.size)||
      !authorized(e,rec.visibility,query->allowed_scopes))continue;
   const pfe_record v{sizeof(pfe_record),rec.domain,{rec.key,rec.key_size},
     {e->owner,e->owner_len},rec.visibility,rec.flags,rec.revision,
     rec.updated,rec.payload.get(),rec.size};
   const auto result=visit(user,&v);
   if(result!=PLF_OK)return result;
  }
  return PLF_OK;
 });
}
plf_status enqueue(pfe_ecosystem* e,const pfe_action* req) noexcept {
 return guarded(e,[&]() -> plf_status {
  if(!req||req->struct_size!=sizeof(*req)||!domain(req->domain)||
     !req->operation||!req->action_id||req->reserved||
     req->flags&~(PFE_FLAG_ALLOW_OFFLINE|PFE_FLAG_REQUIRES_APPROVAL|
                  PFE_FLAG_REQUIRES_NETWORK|PFE_FLAG_SENSITIVE)||
     req->payload_size>PFE_MAX_PAYLOAD||
     (req->payload_size&&!req->payload)||
     !req->max_attempts||req->max_attempts>8||
     req->backoff_ns>86400000000000ull)return PLF_INVALID_ARGUMENT;
  if(job_find(e,req->action_id))return PLF_ALREADY_EXISTS;
  if(e->job_count>=e->max_jobs)return PLF_QUEUE_FULL;
  if(e->revision==UINT64_MAX)return PLF_INVALID_STATE;
  pfe_ecosystem::task* slot=nullptr;
  for(uint32_t i=0;i<e->max_jobs;++i)if(!e->tasks[i].state.action_id){
    slot=&e->tasks[i];break;
  }
  if(!slot)return PLF_INTERNAL_ERROR;
  auto bytes=std::unique_ptr<uint8_t[]>(new(std::nothrow)uint8_t[
    req->payload_size?req->payload_size:1]);
  if(!bytes)return PLF_OUT_OF_MEMORY;
  if(req->payload_size)std::memcpy(bytes.get(),req->payload,req->payload_size);
  slot->request=*req;slot->body=std::move(bytes);
  slot->request.payload=slot->body.get();
  const bool approval=req->flags&(PFE_FLAG_REQUIRES_APPROVAL|PFE_FLAG_SENSITIVE);
  slot->state={sizeof(pfe_job),static_cast<uint32_t>(approval?PFE_JOB_WAIT_APPROVAL:PFE_JOB_PENDING),
               0,req->max_attempts,req->action_id,++e->revision,req->issued_ns,
               PLF_OK,0};
  ++e->job_count;
  audit(e,req->domain,req->operation,approval?2:1,req->action_id,
        req->issued_ns,PLF_OK);
  return PLF_OK;
 });
}
plf_status approve(pfe_ecosystem* e,const pfe_approval* p) noexcept {
 return guarded(e,[&]() -> plf_status {
  if(!p||p->struct_size!=sizeof(*p)||p->reserved||
     (p->decision!=1&&p->decision!=2)||!p->action_id||
     p->issued_ns>=p->expires_ns)return PLF_INVALID_ARGUMENT;
  auto* task=job_find(e,p->action_id);
  if(!task||task->state.state!=PFE_JOB_WAIT_APPROVAL)return PLF_NOT_FOUND;
  if(!authorized(e,static_cast<uint32_t>(task->request.required_scopes),p->scopes))
     return PLF_INVALID_STATE;
  if(p->decision==1){
   task->authorized=true;task->state.state=PFE_JOB_PENDING;
  }else {
   task->state.state=PFE_JOB_CANCELLED;task->state.last_status=PLF_CANCELLED;
  }
  ++e->revision;task->state.revision=e->revision;
  audit(e,task->request.domain,task->request.operation,p->decision,
        p->action_id,p->issued_ns,PLF_OK);
  return PLF_OK;
 });
}
plf_status execute_one(pfe_ecosystem* e,uint64_t id,uint64_t now,
                       pfe_executor executor,void* user) noexcept {
 return guarded(e,[&]() -> plf_status {
  if(!executor||!id||now<e->latest_ns)return PLF_INVALID_ARGUMENT;
  auto* task=job_find(e,id);
  if(!task)return PLF_NOT_FOUND;
  if(task->state.state!=PFE_JOB_PENDING)return PLF_INVALID_STATE;
  if(now<task->state.next_eligible_ns)return PLF_TIMEOUT;
  if(!authorized(e,static_cast<uint32_t>(task->request.required_scopes),
                 static_cast<uint32_t>(task->request.required_scopes))||
     (task->request.flags&PFE_FLAG_SENSITIVE&&!task->authorized))return PLF_INVALID_STATE;
  if((task->request.flags&PFE_FLAG_REQUIRES_NETWORK)&&
     (!e->network||!e->consent))return PLF_INVALID_STATE;
  if(!e->network&&!(task->request.flags&PFE_FLAG_ALLOW_OFFLINE))
      return PLF_INVALID_STATE;
  uint8_t output[PFE_MAX_PAYLOAD]{};
  size_t used=0;
  const auto result=executor(user,&task->request,output,sizeof(output),&used);
  if(used>sizeof(output))return PLF_INCOMPATIBLE_SCHEMA;
  ++task->state.attempts;task->state.last_status=result;
  task->state.state=result==PLF_OK?PFE_JOB_COMPLETED:
      task->state.attempts>=task->state.max_attempts?PFE_JOB_FAILED:PFE_JOB_PENDING;
  if(result!=PLF_OK) {
   const uint32_t shift=task->state.attempts>8?8:task->state.attempts;
   const uint64_t multiplier=uint64_t(1)<<shift;
   task->state.next_eligible_ns=now+task->request.backoff_ns*multiplier;
  }
  task->state.revision=++e->revision;e->latest_ns=now;
  audit(e,task->request.domain,task->request.operation,
        result==PLF_OK?1:0,id,now,result);
  return result;
 });
}
plf_status cancel(pfe_ecosystem* e,uint64_t id) noexcept {
 return guarded(e,[&]() -> plf_status {
  auto* task=job_find(e,id);
  if(!task)return PLF_NOT_FOUND;
  if(task->state.state==PFE_JOB_COMPLETED)return PLF_INVALID_STATE;
  task->state.state=PFE_JOB_CANCELLED;
  task->state.last_status=PLF_CANCELLED;
  task->state.revision=++e->revision;
  return PLF_OK;
 });
}
plf_status job(pfe_ecosystem* e,uint64_t id,pfe_job* out) noexcept {
 return guarded(e,[&]() -> plf_status {
  if(!out||out->struct_size!=sizeof(*out))return PLF_INVALID_ARGUMENT;
  const auto* task=job_find(e,id);if(!task)return PLF_NOT_FOUND;
  *out=task->state;return PLF_OK;
 });
}
plf_status read_audit(pfe_ecosystem* e,uint64_t ordinal,pfe_audit* out) noexcept {
 return guarded(e,[&]() -> plf_status {
  if(!out||out->struct_size!=sizeof(*out)||!ordinal||
     ordinal>e->audit_seq||e->audit_seq-ordinal>=e->audit_count)
     return PLF_NOT_FOUND;
  *out=e->audits[(ordinal-1)%e->max_audit];return PLF_OK;
 });
}
plf_status snapshot(pfe_ecosystem* e,pfe_snapshot* out) noexcept {
 return guarded(e,[&]() -> plf_status {
  if(!out||out->struct_size!=sizeof(*out))return PLF_INVALID_ARGUMENT;
  uint32_t pending=0;
  for(uint32_t i=0;i<e->max_jobs;++i)
   if(e->tasks[i].state.state==PFE_JOB_WAIT_APPROVAL)++pending;
  *out={sizeof(*out),e->record_count,e->job_count,e->audit_count,
        pending,e->consent?1u:0u,e->network?1u:0u,0,
        e->revision,e->owned_bytes,e->latest_ns};
  return PLF_OK;
 });
}
plf_status approve_verified(pfe_ecosystem* e,const pfe_action_gate* grant) noexcept {
 return guarded(e,[&]() -> plf_status {
  if(!grant||grant->struct_size!=sizeof(*grant)||
     !grant->action_id||grant->authorized!=1||
     grant->provider_verified!=1||!grant->approved_scopes||
     !grant->now_ns||grant->now_ns>=grant->expires_ns)
    return PLF_INVALID_ARGUMENT;
  auto* task=job_find(e,grant->action_id);
  if(!task||task->state.state!=PFE_JOB_WAIT_APPROVAL)return PLF_NOT_FOUND;
  if((task->request.required_scopes&grant->approved_scopes)!=
       task->request.required_scopes)return PLF_INVALID_STATE;
  /* Source remains non-authoritative unless host truly supplies a signed,
   * server-verified grant. No client-trusted role escalation. */
  if(e->scopes!=PFE_SCOPE_PRIVATE &&
     (e->scopes&task->request.required_scopes)!=task->request.required_scopes)
    return PLF_INVALID_STATE;
  task->authorized=true;
  task->state.state=PFE_JOB_PENDING;
  task->state.revision=++e->revision;
  audit(e,task->request.domain,task->request.operation,1,
    task->request.action_id,grant->now_ns,PLF_OK);
  return PLF_OK;
 });
}
plf_status retry_decision(pfe_ecosystem* e,uint64_t id,uint64_t now,
                          pfe_job* out) noexcept {
 return guarded(e,[&]() -> plf_status {
  if(!id||!out||out->struct_size!=sizeof(*out))return PLF_INVALID_ARGUMENT;
  const auto* task=job_find(e,id);
  if(!task)return PLF_NOT_FOUND;
  *out=task->state;
  if(task->state.state==PFE_JOB_FAILED||
     task->state.state==PFE_JOB_CANCELLED)return PLF_INVALID_STATE;
  if(task->state.state==PFE_JOB_WAIT_APPROVAL)return PLF_INVALID_STATE;
  return now>=task->state.next_eligible_ns?PLF_OK:PLF_TIMEOUT;
 });
}
const pfe_api_v1 table{
 sizeof(pfe_api_v1),PFE_ABI_MAJOR,PFE_ABI_MINOR,
 create,destroy,consent,network,scopes,put,erase,get,enumerate,
 enqueue,approve,execute_one,cancel,job,read_audit,snapshot,
 approve_verified,retry_decision
};
}
extern "C" const pfe_api_v1* pfe_get_api(uint32_t a,uint32_t b){
 return a==PFE_ABI_MAJOR&&b<=PFE_ABI_MINOR?&table:nullptr;
}
