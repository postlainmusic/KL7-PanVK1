#include "platform/ultimate/postlain_ultimate_runtime.h"
#include <atomic>
#include <new>
#include <cstdint>
#include <limits>
#include <algorithm>
#include <cstddef>
#include <chrono>
#if defined(__ANDROID__) || defined(__linux__)
#include <time.h>
#endif

struct plu_owned_node {
    plu_owned_node* next;
    uint64_t bytes;
    alignas(std::max_align_t) unsigned char data[1];
};
struct plu_session {
    plu_config config{};
    plu_environment environment{};
    plu_snapshot stats{};
    plu_execution_metrics last_execution{};
    bool has_execution=false;
    uint64_t last_now_ns=0;
    uint64_t epoch_used=0;
    uint64_t manual_memory_bytes=0;
    plu_owned_node* allocations=nullptr;
    uint64_t unsafe_until_ns=0;
    bool have_env=false;
    bool recovery_latched=false;
    bool in_callback=false;
    std::atomic_flag gate=ATOMIC_FLAG_INIT;
};
namespace {
struct Lock {
    plu_session* s;
    bool acquired=false;
    explicit Lock(plu_session* owner):s(owner){
        if(s) acquired=!s->gate.test_and_set(std::memory_order_acquire);
    }
    ~Lock(){if(acquired)s->gate.clear(std::memory_order_release);}
};
uint64_t thread_clock_ns() {
#if defined(__ANDROID__) || defined(__linux__)
    timespec t{};
    if(clock_gettime(CLOCK_THREAD_CPUTIME_ID,&t)!=0)return 0;
    return static_cast<uint64_t>(t.tv_sec)*1000000000ULL+
           static_cast<uint64_t>(t.tv_nsec);
#else
    return 0;
#endif
}
uint64_t observation_clock_ns() {
#if defined(__ANDROID__) || defined(__linux__)
    timespec t{};
    if(clock_gettime(CLOCK_MONOTONIC,&t)!=0)return 0;
    return static_cast<uint64_t>(t.tv_sec)*1000000000ULL+
           static_cast<uint64_t>(t.tv_nsec);
#else
    return 0;
#endif
}
uint64_t wall_clock_ns() {
    const auto duration=std::chrono::steady_clock::now().time_since_epoch();
    return static_cast<uint64_t>(
        std::chrono::duration_cast<std::chrono::nanoseconds>(duration).count());
}
bool monotonic(plu_session* s,uint64_t now) {
    return now>=s->last_now_ns;
}
uint64_t saturated_add(uint64_t a,uint64_t b) {
    return b>UINT64_MAX-a ? UINT64_MAX:a+b;
}
bool environment_valid(const plu_environment* e) {
    if(!e || e->struct_size!=sizeof(*e) || e->reserved ||
       (e->observed_mask & ~(PLP_ACTIVE_ENV_THERMAL|PLP_ACTIVE_ENV_MEMORY|PLP_ACTIVE_ENV_POWER)))
       return false;
    if((e->observed_mask & PLP_ACTIVE_ENV_THERMAL) && e->thermal_status>6)return false;
    if((e->observed_mask & PLP_ACTIVE_ENV_MEMORY) && e->memory_low>1)return false;
    if((e->observed_mask & PLP_ACTIVE_ENV_POWER) && e->power_save>1)return false;
    return true;
}
bool risky(const plu_environment& e) {
    return e.thermal_status>=3 || e.memory_low ||
        ((e.observed_mask&PLP_ACTIVE_ENV_POWER) && e.power_save);
}
plf_status calculate(plu_session* s,const plu_work* req,plu_decision& d) {
    if(!req || req->struct_size!=sizeof(*req) || req->kind<PLU_WORK_CPU ||
       req->kind>PLU_WORK_MAINTENANCE || req->importance<PLP_ACTIVE_WORK_CRITICAL ||
       req->importance>PLP_ACTIVE_WORK_OPTIONAL || !req->units)
       return PLF_INVALID_ARGUMENT;
    if(!monotonic(s,req->now_ns))return PLF_INVALID_STATE;
    d={};d.struct_size=sizeof(d);d.generation=s->stats.generation;
    d.disposition=PLU_DISPATCH_DEFER;
    if(s->stats.shutdown) {d.reason_flags=PLU_REASON_SHUTDOWN;return PLF_OK;}
    if(!s->stats.foreground && req->importance!=PLP_ACTIVE_WORK_CRITICAL){
        d.reason_flags=PLU_REASON_BACKGROUND;return PLF_OK;
    }
    if(req->deadline_ns && req->now_ns>req->deadline_ns){
        d.reason_flags=PLU_REASON_DEADLINE;return PLF_OK;
    }
    if(!s->have_env || req->now_ns<s->environment.monotonic_ns ||
       req->now_ns-s->environment.monotonic_ns>s->config.observation_max_age_ns) {
        d.reason_flags=PLU_REASON_UNOBSERVED;
        return PLF_OK;
    }
    plp_active_environment env{};
    env.struct_size=sizeof(env);
    env.observed_mask=s->environment.observed_mask;
    env.thermal_status=s->environment.thermal_status;
    env.memory_low=s->environment.memory_low;
    env.power_save=s->environment.power_save;
    env.monotonic_ns=s->environment.monotonic_ns;
    plp_active_work_request input{};
    input.struct_size=sizeof(input);input.importance=req->importance;
    input.now_ns=req->now_ns;input.max_age_ns=s->config.observation_max_age_ns;
    plp_active_work_decision decision{};decision.struct_size=sizeof(decision);
    const auto rc=plp_active_admit_work(&env,&input,&decision);
    if(rc!=PLF_OK) {d.reason_flags=PLU_REASON_UNOBSERVED;return PLF_OK;}
    d.quota_permille=decision.suggested_work_permille;
    if(decision.reason_flags&PLP_ACTIVE_ADMIT_REASON_THERMAL)d.reason_flags|=PLU_REASON_THERMAL;
    if(decision.reason_flags&PLP_ACTIVE_ADMIT_REASON_MEMORY)d.reason_flags|=PLU_REASON_MEMORY;
    if(decision.reason_flags&PLP_ACTIVE_ADMIT_REASON_POWER)d.reason_flags|=PLU_REASON_POWER;
    if(s->recovery_latched && req->now_ns<s->unsafe_until_ns &&
       req->importance!=PLP_ACTIVE_WORK_CRITICAL){
        d.reason_flags|=PLU_REASON_COOLDOWN;
        d.quota_permille=0;
        return PLF_OK;
    }
    if(s->config.maximum_memory_bytes &&
       (req->owned_memory_bytes>s->config.maximum_memory_bytes ||
        s->stats.live_memory_bytes >
           s->config.maximum_memory_bytes-req->owned_memory_bytes)) {
        d.reason_flags|=PLU_REASON_BUDGET;
        d.quota_permille=0;
        return PLF_OK;
    }
    if(decision.disposition==PLP_ACTIVE_ADMIT_DEFER)return PLF_OK;
    const uint64_t quota=static_cast<uint64_t>(req->units)*
          decision.suggested_work_permille/1000ULL;
    uint64_t allowed=quota;
    if(s->config.limit_units_per_epoch) {
        uint64_t remaining=s->epoch_used>=s->config.limit_units_per_epoch?0:
                       s->config.limit_units_per_epoch-s->epoch_used;
        allowed=std::min(allowed,remaining);
        if(remaining<quota)d.reason_flags|=PLU_REASON_BUDGET;
    }
    if(!allowed) {
        d.quota_permille=0;return PLF_OK;
    }
    d.admitted_units=static_cast<uint32_t>(allowed);
    /* Report effective quota after both policy and epoch budgeting, not
     * only the thermal suggestion. A partial epoch must not claim 1000/1000. */
    d.quota_permille=static_cast<uint32_t>(
        static_cast<uint64_t>(d.admitted_units)*1000ULL/req->units);
    d.disposition=(allowed<req->units || decision.disposition==PLP_ACTIVE_ADMIT_REDUCE)?
          PLU_DISPATCH_REDUCE:PLU_DISPATCH_RUN;
    return PLF_OK;
}
} // namespace

extern "C" plf_status plu_create(const plu_config* cfg,plu_session** out) {
    if(!cfg || !out || cfg->struct_size!=sizeof(*cfg) || cfg->reserved ||
       cfg->reserved2 || !cfg->observation_max_age_ns || *out)return PLF_INVALID_ARGUMENT;
    auto* s=new(std::nothrow)plu_session();
    if(!s)return PLF_OUT_OF_MEMORY;
    s->config=*cfg;
    s->stats.struct_size=sizeof(s->stats);
    s->stats.foreground=1;
    *out=s;return PLF_OK;
}
extern "C" plf_status plu_destroy(plu_session** owner) {
    if(!owner || !*owner)return PLF_INVALID_ARGUMENT;
    auto* s=*owner; Lock guard(s);
    if(!guard.acquired || s->in_callback)return PLF_INVALID_STATE;
    if(s->stats.live_memory_bytes || s->allocations)return PLF_INVALID_STATE;
    guard.acquired=false;
    s->gate.clear(std::memory_order_release);
    delete s;*owner=nullptr;
    return PLF_OK;
}
extern "C" plf_status plu_observe(plu_session* s,const plu_environment* e) {
    if(!s)return PLF_INVALID_ARGUMENT;
    Lock lock(s);if(!lock.acquired || s->in_callback)return PLF_INVALID_STATE;
    if(!environment_valid(e)) {++s->stats.rejected_events;return PLF_INVALID_ARGUMENT;}
    if(!monotonic(s,e->monotonic_ns) ||
       (s->have_env && e->monotonic_ns<=s->environment.monotonic_ns)) {
        ++s->stats.rejected_events;return PLF_INVALID_STATE;
    }
    if(!(e->observed_mask&PLP_ACTIVE_ENV_THERMAL) ||
       !(e->observed_mask&PLP_ACTIVE_ENV_MEMORY)) {
        ++s->stats.rejected_events;return PLF_NOT_FOUND;
    }
    // A new unsafe observation extends cooldown; a cool observation cannot
    // clear the latch before the last cooldown timestamp has elapsed.
    if(risky(*e)) {
        s->recovery_latched=true;
        s->unsafe_until_ns=saturated_add(e->monotonic_ns,s->config.recovery_cooldown_ns);
    } else if(e->monotonic_ns>=s->unsafe_until_ns) {
        s->recovery_latched=false;
    }
    s->environment=*e;s->have_env=true;
    s->stats.observation_valid=1;
    s->last_now_ns=e->monotonic_ns;
    s->stats.last_observation_ns=e->monotonic_ns;
    s->stats.recovery_until_ns=s->unsafe_until_ns;
    ++s->stats.accepted_events;++s->stats.generation;
    return PLF_OK;
}
extern "C" plf_status plu_event(plu_session* s,uint32_t kind,uint64_t now) {
    if(!s)return PLF_INVALID_ARGUMENT;
    Lock lock(s);if(!lock.acquired || s->in_callback)return PLF_INVALID_STATE;
    if(!monotonic(s,now) || kind<PLU_EVENT_OBSERVATION || kind>PLU_EVENT_SHUTDOWN ||
       kind==PLU_EVENT_OBSERVATION) {
        ++s->stats.rejected_events;return PLF_INVALID_ARGUMENT;
    }
    s->last_now_ns=now;
    if(kind==PLU_EVENT_FOREGROUND)s->stats.foreground=1;
    if(kind==PLU_EVENT_BACKGROUND)s->stats.foreground=0;
    if(kind==PLU_EVENT_SHUTDOWN)s->stats.shutdown=1;
    ++s->stats.accepted_events;++s->stats.generation;
    return PLF_OK;
}
extern "C" plf_status plu_decide(plu_session* s,const plu_work* req,plu_decision* out) {
    if(!s || !out || out->struct_size!=sizeof(*out))return PLF_INVALID_ARGUMENT;
    Lock lock(s);if(!lock.acquired || s->in_callback)return PLF_INVALID_STATE;
    plu_decision computed{};const auto result=calculate(s,req,computed);
    if(result==PLF_OK)*out=computed;
    return result;
}
extern "C" plf_status plu_execute(plu_session* s,const plu_work* req,
                       plu_work_callback callback,void* user,plu_decision* out) {
    if(!s || !callback || !out || out->struct_size!=sizeof(*out))return PLF_INVALID_ARGUMENT;
    Lock lock(s);if(!lock.acquired || s->in_callback)return PLF_INVALID_STATE;
    plu_decision d{};const auto status=calculate(s,req,d);
    if(status!=PLF_OK)return status;
    s->last_now_ns=req->now_ns;
    if(d.disposition==PLU_DISPATCH_DEFER) {
        ++s->stats.deferred_count;
        s->last_execution={};
        s->last_execution.struct_size=sizeof(s->last_execution);
        s->last_execution.work_kind=req->kind;
        s->last_execution.disposition=d.disposition;
        s->last_execution.recorded_generation=d.generation;
        s->last_execution.callback_status=static_cast<uint32_t>(PLF_NOT_FOUND);
        s->has_execution=true;
        *out=d;return PLF_OK;
    }
    // Admission counts completed work only after callback returns success.
    // The callback is synchronous; its owned-memory request must be released
    // or recorded separately by the owner, never assumed free here.
    s->in_callback=true;
    const uint64_t begin_wall=wall_clock_ns();
    const uint64_t begin_thread=thread_clock_ns();
    plf_status done=PLF_INTERNAL_ERROR;
    try {done=callback(user,d.admitted_units);}catch(...){done=PLF_INTERNAL_ERROR;}
    const uint64_t end_thread=thread_clock_ns();
    const uint64_t end_wall=wall_clock_ns();
    s->in_callback=false;
    plu_execution_metrics metrics{};
    metrics.struct_size=sizeof(metrics);
    metrics.work_kind=req->kind;
    metrics.disposition=d.disposition;
    metrics.recorded_generation=d.generation;
    metrics.callback_status=static_cast<uint32_t>(done);
    metrics.completed_units=done==PLF_OK?d.admitted_units:0;
    if(end_wall>=begin_wall && begin_wall){
        metrics.valid_mask|=PLU_METRIC_WALL;
        metrics.callback_wall_ns=end_wall-begin_wall;
        /* The request deadline shares Android monotonic origin on Android.
         * We do NOT terminate a running callback when it expires. */
        if(req->deadline_ns) {
            const uint64_t actual_end=observation_clock_ns();
            if(actual_end) {
                metrics.valid_mask|=PLU_METRIC_DEADLINE;
                metrics.deadline_missed=actual_end>req->deadline_ns?1U:0U;
            }
        }
    }
    if(begin_thread && end_thread>=begin_thread){
        metrics.valid_mask|=PLU_METRIC_THREAD_CPU;
        metrics.callback_thread_cpu_ns=end_thread-begin_thread;
    }
    s->last_execution=metrics;s->has_execution=true;
    /* A failed callback still consumed an admitted execution opportunity.
     * Charge its quota to prevent unbounded failing retries in one epoch;
     * completed and failed units remain reported separately. */
    s->epoch_used=saturated_add(s->epoch_used,d.admitted_units);
    if(done==PLF_OK){
        s->stats.work_completed_units=saturated_add(s->stats.work_completed_units,d.admitted_units);
        if(d.disposition==PLU_DISPATCH_RUN)++s->stats.run_count;
        else ++s->stats.reduced_count;
    } else {
        s->stats.work_failed_units=saturated_add(s->stats.work_failed_units,d.admitted_units);
    }
    *out=d;
    return done;
}
extern "C" plf_status plu_memory(plu_session* s,uint64_t bytes,uint32_t allocating) {
    if(!s)return PLF_INVALID_ARGUMENT;
    Lock lock(s);if(!lock.acquired || s->in_callback)return PLF_INVALID_STATE;
    plp_owned_memory tracked{};tracked.struct_size=sizeof(tracked);
    tracked.live_bytes=s->stats.live_memory_bytes;
    tracked.peak_bytes=s->stats.peak_memory_bytes;
    if(!allocating && bytes>s->manual_memory_bytes)return PLF_INVALID_STATE;
    if(allocating && s->config.maximum_memory_bytes &&
       (bytes>s->config.maximum_memory_bytes ||
        s->stats.live_memory_bytes>s->config.maximum_memory_bytes-bytes))
        return PLF_INVALID_STATE;
    auto result=plp_owned_memory_change(&tracked,bytes,allocating);
    if(result==PLF_OK){
        s->stats.live_memory_bytes=tracked.live_bytes;
        s->stats.peak_memory_bytes=tracked.peak_bytes;
        if(allocating)s->manual_memory_bytes+=bytes;
        else s->manual_memory_bytes-=bytes;
    }
    return result;
}
extern "C" plf_status plu_alloc(plu_session* s,uint64_t bytes,void** out) {
    if(!s || !out || *out || !bytes)return PLF_INVALID_ARGUMENT;
    Lock lock(s);if(!lock.acquired || s->in_callback)return PLF_INVALID_STATE;
    constexpr size_t prefix=offsetof(plu_owned_node,data);
    if(bytes>static_cast<uint64_t>(SIZE_MAX-prefix) ||
       s->stats.live_memory_bytes>UINT64_MAX-bytes)
        return PLF_OUT_OF_MEMORY;
    if(s->config.maximum_memory_bytes &&
       (bytes>s->config.maximum_memory_bytes ||
        s->stats.live_memory_bytes>s->config.maximum_memory_bytes-bytes))
        return PLF_INVALID_STATE;
    /* Placement-new initializes the full node object, including any trailing
     * struct padding. Allocating only prefix+1 overflows for a 1-byte payload. */
    const size_t allocation_size=std::max(sizeof(plu_owned_node),
                                            prefix+static_cast<size_t>(bytes));
    void* raw=::operator new(allocation_size,std::nothrow);
    if(!raw)return PLF_OUT_OF_MEMORY;
    auto* node=new(raw) plu_owned_node{};
    node->bytes=bytes;
    node->next=s->allocations;
    s->allocations=node;
    s->stats.live_memory_bytes+=bytes;
    s->stats.peak_memory_bytes=std::max(s->stats.peak_memory_bytes,s->stats.live_memory_bytes);
    *out=static_cast<void*>(node->data);
    return PLF_OK;
}
extern "C" plf_status plu_free(plu_session* s,void* pointer) {
    if(!s || !pointer)return PLF_INVALID_ARGUMENT;
    Lock lock(s);if(!lock.acquired || s->in_callback)return PLF_INVALID_STATE;
    auto** slot=&s->allocations;
    while(*slot && static_cast<void*>((*slot)->data)!=pointer)slot=&(*slot)->next;
    if(!*slot)return PLF_NOT_FOUND;
    auto* node=*slot;
    *slot=node->next;
    s->stats.live_memory_bytes-=node->bytes;
    node->~plu_owned_node();
    ::operator delete(node);
    return PLF_OK;
}
extern "C" plf_status plu_last_execution(plu_session* s,
                                            plu_execution_metrics* out) {
    if(!s || !out || out->struct_size!=sizeof(*out))return PLF_INVALID_ARGUMENT;
    Lock lock(s);if(!lock.acquired || s->in_callback)return PLF_INVALID_STATE;
    if(!s->has_execution)return PLF_NOT_FOUND;
    *out=s->last_execution;
    return PLF_OK;
}
namespace {
struct BufferedCall {
    plu_buffered_callback callback;
    void* user;
    void* scratch;
    uint64_t bytes;
};
plf_status buffered_invoke(void* user,uint32_t units) {
    auto* context=static_cast<BufferedCall*>(user);
    return context->callback(context->user,units,context->scratch,context->bytes);
}
}
extern "C" plf_status plu_execute_buffered(plu_session* s,const plu_work* req,
                                   plu_buffered_callback callback,void* user,
                                   plu_decision* out) {
    if(!s || !req || !callback || !out ||
       out->struct_size!=sizeof(*out))return PLF_INVALID_ARGUMENT;
    plu_decision admission{};admission.struct_size=sizeof(admission);
    const auto assessed=plu_decide(s,req,&admission);
    if(assessed!=PLF_OK)return assessed;
    if(admission.disposition==PLU_DISPATCH_DEFER)
        return plu_execute(s,req,
            [](void*,uint32_t)->plf_status{return PLF_INTERNAL_ERROR;},
            nullptr,out);
    void* scratch=nullptr;
    if(req->owned_memory_bytes) {
        const auto allocated=plu_alloc(s,req->owned_memory_bytes,&scratch);
        if(allocated!=PLF_OK)return allocated;
    }
    plu_work admitted=*req;
    /* The allocated scratch has already consumed the requested payload
     * budget. Do not count it a second time when evaluating work. */
    admitted.owned_memory_bytes=0;
    BufferedCall context{callback,user,scratch,req->owned_memory_bytes};
    const auto ran=plu_execute(s,&admitted,buffered_invoke,&context,out);
    plf_status released=PLF_OK;
    if(scratch)released=plu_free(s,scratch);
    return ran!=PLF_OK?ran:released;
}
extern "C" plf_status plu_epoch_reset(plu_session* s,uint64_t now) {
    if(!s)return PLF_INVALID_ARGUMENT;
    Lock lock(s);if(!lock.acquired || s->in_callback)return PLF_INVALID_STATE;
    if(!monotonic(s,now))return PLF_INVALID_STATE;
    s->epoch_used=0;s->last_now_ns=now;
    return PLF_OK;
}
extern "C" plf_status plu_snapshot_state(plu_session* s,plu_snapshot* out) {
    if(!s || !out || out->struct_size!=sizeof(*out))return PLF_INVALID_ARGUMENT;
    Lock lock(s);if(!lock.acquired || s->in_callback)return PLF_INVALID_STATE;
    *out=s->stats;return PLF_OK;
}
