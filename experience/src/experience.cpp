#include "experience/abi/postlain_experience.h"
#include <atomic>
#include <cstdint>
#include <new>
#include <thread>
#include <utility>

struct EventEnvelope {
  ple_event event{};
  uint64_t route_id=0, event_sequence=0;
};
struct StateSlot {
  uint64_t key=0, revision=0;
  int64_t value=0;
};
struct RouteSlot {
  uint64_t id=0;
  ple_route_rule rule{};
};
struct ple_engine {
  std::atomic_flag gate = ATOMIC_FLAG_INIT;
  const std::thread::id owner = std::this_thread::get_id();
  plp_host* platform = nullptr; /* borrowed, never destroyed */
  ple_state state = PLE_CREATED;
  EventEnvelope* ring = nullptr; /* allocated exactly once */
  StateSlot states[PLE_MAX_STATE_SLOTS]{};
  RouteSlot routes[PLE_MAX_ROUTES]{};
  uint32_t state_count=0, route_count=0;
  uint64_t state_revision=0, next_route_id=0, event_sequence=0;
  uint64_t routed_events=0, purged_events=0;
  uint64_t session_generation=0, lifecycle_revision=0;
  bool timeline_initialized=false;
  uint64_t timeline_now=0, timeline_active=0, timeline_paused=0, timeline_idle=0;
  uint64_t timeline_sequence=0;
  uint32_t capacity = 0, head = 0, depth = 0;
  uint32_t width = 0, height = 0;
  bool has_surface = false, in_frame = false;
  uint64_t generation = 0, owned = 0, memory_limit = 0, frame_budget = 0;
  uint64_t started = 0, completed = 0, aborted = 0, missed = 0;
  uint64_t last_frame = 0, max_frame = 0, last_clock = 0, last_event_clock = 0;
  uint64_t accepted = 0, rejected = 0, faults = 0;
  uint64_t open_seq = 0, open_time = 0, open_gen = 0;
  ~ple_engine() { delete[] ring; }
};

namespace {
struct Unlock {
  ple_engine* e;
  ~Unlock() { e->gate.clear(std::memory_order_release); }
};
template<typename F> plf_status guarded(ple_engine* e,F&& fn) noexcept {
  if (!e) return PLF_INVALID_ARGUMENT;
  if (e->gate.test_and_set(std::memory_order_acquire)) return PLF_INVALID_STATE;
  Unlock unlock{e};
  if (e->owner != std::this_thread::get_id()) return PLF_INVALID_STATE;
  try { return std::forward<F>(fn)(); }
  catch (const std::bad_alloc&) { return PLF_OUT_OF_MEMORY; }
  catch (...) { return PLF_INTERNAL_ERROR; }
}
void abort_frame(ple_engine* e) noexcept {
  if (e->in_frame) { e->in_frame=false; ++e->aborted; }
}
void clear_events(ple_engine* e) noexcept {
  e->head=0; e->depth=0; e->last_event_clock=0;
}
void reset_session(ple_engine* e) noexcept {
  e->timeline_initialized=false; e->timeline_now=0; e->last_clock=0;
  e->timeline_active=0; e->timeline_paused=0; e->timeline_idle=0;
  e->timeline_sequence=0;
}
plf_status advance_clock(ple_engine* e,uint64_t now) noexcept {
  if (now<e->last_clock) return PLF_INVALID_ARGUMENT;
  if (!e->timeline_initialized) {
    e->timeline_initialized=true; e->timeline_now=now; e->last_clock=now;
    ++e->timeline_sequence;
    return PLF_OK;
  }
  const uint64_t delta=now-e->timeline_now;
  uint64_t* bucket=e->state==PLE_ACTIVE ? &e->timeline_active :
      e->state==PLE_SUSPENDED ? &e->timeline_paused : &e->timeline_idle;
  if (delta>UINT64_MAX-*bucket || e->timeline_sequence==UINT64_MAX)
    return PLF_INVALID_ARGUMENT;
  *bucket+=delta; e->timeline_now=now; e->last_clock=now;
  ++e->timeline_sequence;
  return PLF_OK;
}
void fill_timeline(const ple_engine* e,ple_timeline_snapshot* out) noexcept {
  ple_timeline_snapshot data{};
  data.struct_size=sizeof(data);
  data.session_generation=e->session_generation;
  data.lifecycle_revision=e->lifecycle_revision;
  data.now_ns=e->timeline_now;
  data.active_ns=e->timeline_active;
  data.paused_ns=e->timeline_paused;
  data.idle_ns=e->timeline_idle;
  data.sequence=e->timeline_sequence;
  data.current_frame_sequence=e->in_frame ? e->open_seq : 0;
  *out=data;
}
bool valid_frame(const ple_engine* e,const ple_frame_token* t) noexcept {
  return t && t->struct_size==sizeof(*t) && t->reserved==0 &&
    e->state==PLE_ACTIVE && e->in_frame &&
    t->sequence==e->open_seq && t->surface_generation==e->open_gen &&
    t->started_ns==e->open_time &&
    t->deadline_ns==(e->frame_budget?e->open_time+e->frame_budget:0);
}
uint64_t pick_route(const ple_engine* e,const ple_event* event) noexcept {
  uint64_t best=0;
  uint32_t best_priority=0;
  const uint32_t bit=1u << (event->kind-1);
  for (const auto& route : e->routes) {
    if (!route.id || !(route.rule.kind_mask & bit) ||
        (route.rule.match_code && route.rule.code!=event->code)) continue;
    if (!best || route.rule.priority>best_priority ||
        (route.rule.priority==best_priority && route.id<best)) {
      best=route.id; best_priority=route.rule.priority;
    }
  }
  return best;
}
plf_status create(const ple_create_options* o,ple_engine** out) noexcept {
  if (!out) return PLF_INVALID_ARGUMENT;
  *out=nullptr;
  if (!o || o->struct_size!=sizeof(*o) || !o->platform_host ||
      o->event_capacity==0 || o->event_capacity>PLE_MAX_EVENTS ||
      o->reserved[0] || o->reserved[1]) return PLF_INVALID_ARGUMENT;
  const uint64_t required=sizeof(ple_engine)+
      static_cast<uint64_t>(o->event_capacity)*sizeof(EventEnvelope);
  if (o->memory_budget_bytes<required) return PLF_OUT_OF_MEMORY;
  const auto* p=plp_get_api(PLP_ABI_MAJOR,PLP_ABI_MINOR);
  if (!p || p->struct_size<sizeof(plp_api_v1) || !p->snapshot)
    return PLF_INCOMPATIBLE_SERVICE;
  plp_runtime_snapshot snapshot{};
  snapshot.struct_size=sizeof(snapshot);
  const auto status=p->snapshot(o->platform_host,&snapshot);
  if (status!=PLF_OK) return status;
  auto* e=new(std::nothrow) ple_engine();
  if (!e) return PLF_OUT_OF_MEMORY;
  e->ring=new(std::nothrow) EventEnvelope[o->event_capacity]{};
  if (!e->ring) { delete e; return PLF_OUT_OF_MEMORY; }
  e->platform=o->platform_host;
  e->capacity=o->event_capacity; e->owned=required;
  e->memory_limit=o->memory_budget_bytes; e->frame_budget=o->frame_budget_ns;
  *out=e; return PLF_OK;
}
plf_status destroy_checked(ple_engine** p) noexcept {
  if (!p || !*p) return PLF_INVALID_ARGUMENT;
  auto* e=*p;
  if (e->gate.test_and_set(std::memory_order_acquire)) return PLF_INVALID_STATE;
  if (e->owner!=std::this_thread::get_id() ||
      (e->state!=PLE_CREATED && e->state!=PLE_STOPPED) || e->in_frame) {
    e->gate.clear(std::memory_order_release);
    return PLF_INVALID_STATE;
  }
  delete e; *p=nullptr; return PLF_OK;
}
plf_status prepare(ple_engine* e) noexcept {
  return guarded(e,[&]()->plf_status {
    if (e->state!=PLE_CREATED && e->state!=PLE_STOPPED) return PLF_INVALID_STATE;
    if (e->session_generation==UINT64_MAX ||
        e->lifecycle_revision==UINT64_MAX) return PLF_INVALID_STATE;
    ++e->session_generation; ++e->lifecycle_revision;
    reset_session(e);
    e->state=PLE_READY; return PLF_OK;
  });
}
plf_status attach_surface(ple_engine* e,const ple_surface* s) noexcept {
  return guarded(e,[&]()->plf_status {
    if (!s || s->struct_size!=sizeof(*s) || s->reserved || !s->native_surface ||
        !s->width || !s->height || !s->generation) return PLF_INVALID_ARGUMENT;
    if (e->state!=PLE_READY && e->state!=PLE_ACTIVE &&
        e->state!=PLE_SUSPENDED) return PLF_INVALID_STATE;
    if (s->generation<=e->generation || e->lifecycle_revision==UINT64_MAX) return PLF_INVALID_STATE;
    ++e->lifecycle_revision;
    abort_frame(e); clear_events(e);
    e->has_surface=true; e->generation=s->generation;
    e->width=s->width; e->height=s->height;
    if (e->state==PLE_ACTIVE) e->state=PLE_SUSPENDED;
    return PLF_OK;
  });
}
plf_status detach_surface(ple_engine* e) noexcept {
  return guarded(e,[&]()->plf_status {
    if (e->state!=PLE_READY && e->state!=PLE_ACTIVE &&
        e->state!=PLE_SUSPENDED) return PLF_INVALID_STATE;
    if (!e->has_surface) return PLF_NOT_FOUND;
    if (e->lifecycle_revision==UINT64_MAX) return PLF_INVALID_STATE;
    ++e->lifecycle_revision;
    abort_frame(e); clear_events(e);
    e->has_surface=false; e->width=0; e->height=0;
    if (e->state==PLE_ACTIVE) e->state=PLE_SUSPENDED;
    return PLF_OK;
  });
}
plf_status activate(ple_engine* e) noexcept {
  return guarded(e,[&]()->plf_status {
    if (e->state!=PLE_READY || !e->has_surface) return PLF_INVALID_STATE;
    if (e->lifecycle_revision==UINT64_MAX) return PLF_INVALID_STATE;
    ++e->lifecycle_revision; e->state=PLE_ACTIVE; return PLF_OK;
  });
}
plf_status suspend(ple_engine* e) noexcept {
  return guarded(e,[&]()->plf_status {
    if (e->state!=PLE_ACTIVE || e->in_frame) return PLF_INVALID_STATE;
    if (e->lifecycle_revision==UINT64_MAX) return PLF_INVALID_STATE;
    ++e->lifecycle_revision; e->state=PLE_SUSPENDED; return PLF_OK;
  });
}
plf_status resume(ple_engine* e) noexcept {
  return guarded(e,[&]()->plf_status {
    if (e->state!=PLE_SUSPENDED || !e->has_surface) return PLF_INVALID_STATE;
    if (e->lifecycle_revision==UINT64_MAX) return PLF_INVALID_STATE;
    ++e->lifecycle_revision; e->state=PLE_ACTIVE; return PLF_OK;
  });
}
plf_status stop(ple_engine* e) noexcept {
  return guarded(e,[&]()->plf_status {
    if (e->state==PLE_STOPPED) return PLF_OK;
    if (e->lifecycle_revision==UINT64_MAX) return PLF_INVALID_STATE;
    ++e->lifecycle_revision;
    abort_frame(e); clear_events(e);
    for (auto& slot:e->states) slot={};
    for (auto& slot:e->routes) slot={};
    e->state_count=0; e->route_count=0;
    e->has_surface=false; e->width=0; e->height=0;
    e->state=PLE_STOPPED; return PLF_OK;
  });
}
plf_status report_fault(ple_engine* e) noexcept {
  return guarded(e,[&]()->plf_status {
    if (e->state!=PLE_READY && e->state!=PLE_ACTIVE &&
        e->state!=PLE_SUSPENDED) return PLF_INVALID_STATE;
    if (e->lifecycle_revision==UINT64_MAX) return PLF_INVALID_STATE;
    ++e->lifecycle_revision;
    abort_frame(e); clear_events(e);
    ++e->faults; e->state=PLE_FAULTED; return PLF_OK;
  });
}
plf_status recover(ple_engine* e) noexcept {
  return guarded(e,[&]()->plf_status {
    if (e->state!=PLE_FAULTED) return PLF_INVALID_STATE;
    /* Force a new host surface generation after GPU-side recovery. */
    if (e->lifecycle_revision==UINT64_MAX) return PLF_INVALID_STATE;
    ++e->lifecycle_revision;
    e->has_surface=false; e->width=0; e->height=0;
    e->state=PLE_READY; return PLF_OK;
  });
}
plf_status begin_frame(ple_engine* e,uint64_t ns,ple_frame_token* out) noexcept {
  return guarded(e,[&]()->plf_status {
    if (!out || out->struct_size!=sizeof(*out)) return PLF_INVALID_ARGUMENT;
    if (e->state!=PLE_ACTIVE || !e->has_surface || e->in_frame ||
        e->started==UINT64_MAX) return PLF_INVALID_STATE;
    if (ns<e->last_clock || (e->frame_budget &&
        ns>UINT64_MAX-e->frame_budget)) return PLF_INVALID_ARGUMENT;
    const auto clock_status=advance_clock(e,ns);
    if (clock_status!=PLF_OK) return clock_status;
    e->in_frame=true;
    e->open_time=ns; e->open_gen=e->generation; e->open_seq=++e->started;
    ple_frame_token token{};
    token.struct_size=sizeof(token); token.sequence=e->open_seq;
    token.surface_generation=e->open_gen; token.started_ns=ns;
    token.deadline_ns=e->frame_budget?ns+e->frame_budget:0;
    *out=token; return PLF_OK;
  });
}
plf_status end_frame(ple_engine* e,const ple_frame_token* t,uint64_t ns) noexcept {
  return guarded(e,[&]()->plf_status {
    if (!t || t->struct_size!=sizeof(*t) || t->reserved)
      return PLF_INVALID_ARGUMENT;
    if (!valid_frame(e,t))
      return PLF_INVALID_STATE;
    if (ns<e->open_time || ns<e->last_clock) return PLF_INVALID_ARGUMENT;
    const uint64_t duration=ns-e->open_time;
    const auto clock_status=advance_clock(e,ns);
    if (clock_status!=PLF_OK) return clock_status;
    e->last_frame=duration;
    if (duration>e->max_frame) e->max_frame=duration;
    if (e->frame_budget && duration>e->frame_budget) ++e->missed;
    ++e->completed; e->in_frame=false; return PLF_OK;
  });
}
plf_status push_event(ple_engine* e,const ple_event* event) noexcept {
  return guarded(e,[&]()->plf_status {
    if (!event || event->struct_size!=sizeof(*event) || event->reserved ||
        event->kind<PLE_EVENT_KEY || event->kind>PLE_EVENT_SYSTEM)
      return PLF_INVALID_ARGUMENT;
    if (e->state!=PLE_ACTIVE || !e->has_surface ||
        event->surface_generation!=e->generation ||
        event->timestamp_ns<e->last_event_clock) {
      ++e->rejected; return PLF_INVALID_STATE;
    }
    if (e->depth==e->capacity) { ++e->rejected; return PLF_QUEUE_FULL; }
    if (e->event_sequence==UINT64_MAX) return PLF_INVALID_STATE;
    const uint64_t route=pick_route(e,event);
    auto& item=e->ring[(e->head+e->depth)%e->capacity];
    item.event=*event; item.route_id=route; item.event_sequence=++e->event_sequence;
    ++e->depth; ++e->accepted;
    if (route) ++e->routed_events;
    e->last_event_clock=event->timestamp_ns;
    return PLF_OK;
  });
}
plf_status pop_event(ple_engine* e,ple_event* out) noexcept {
  return guarded(e,[&]()->plf_status {
    if (!out || out->struct_size!=sizeof(*out)) return PLF_INVALID_ARGUMENT;
    if (e->state!=PLE_ACTIVE && e->state!=PLE_SUSPENDED)
      return PLF_INVALID_STATE;
    if (!e->depth) return PLF_NOT_FOUND;
    *out=e->ring[e->head].event; e->head=(e->head+1)%e->capacity;
    --e->depth; return PLF_OK;
  });
}
plf_status snapshot(ple_engine* e,ple_snapshot* out) noexcept {
  return guarded(e,[&]()->plf_status {
    if (!out || out->struct_size!=sizeof(*out)) return PLF_INVALID_ARGUMENT;
    ple_snapshot s{};
    s.struct_size=sizeof(s); s.state=e->state;
    s.has_surface=e->has_surface?1u:0u; s.queued_events=e->depth;
    s.event_capacity=e->capacity; s.surface_generation=e->generation;
    s.owned_bytes=e->owned; s.memory_budget_bytes=e->memory_limit;
    s.frame_budget_ns=e->frame_budget;
    s.frames_started=e->started; s.frames_completed=e->completed;
    s.frames_aborted=e->aborted; s.frame_deadline_misses=e->missed;
    s.last_frame_ns=e->last_frame; s.max_frame_ns=e->max_frame;
    s.events_accepted=e->accepted; s.events_rejected=e->rejected;
    s.faults=e->faults; *out=s; return PLF_OK;
  });
}

/* ABI 1.1 Experience Kernel. No allocation on any of these paths. */
plf_status cancel_frame(ple_engine* e,const ple_frame_token* t) noexcept {
  return guarded(e,[&]()->plf_status {
    if (!valid_frame(e,t)) return PLF_INVALID_STATE;
    abort_frame(e); return PLF_OK;
  });
}
plf_status timeline_step(ple_engine* e,uint64_t now,ple_timeline_snapshot* out) noexcept {
  return guarded(e,[&]()->plf_status {
    if (!out || out->struct_size!=sizeof(*out)) return PLF_INVALID_ARGUMENT;
    if (e->state!=PLE_READY && e->state!=PLE_ACTIVE &&
        e->state!=PLE_SUSPENDED) return PLF_INVALID_STATE;
    const auto status=advance_clock(e,now);
    if (status==PLF_OK) fill_timeline(e,out);
    return status;
  });
}
plf_status timeline_snapshot(ple_engine* e,ple_timeline_snapshot* out) noexcept {
  return guarded(e,[&]()->plf_status {
    if (!out || out->struct_size!=sizeof(*out)) return PLF_INVALID_ARGUMENT;
    fill_timeline(e,out); return PLF_OK;
  });
}
plf_status state_put(ple_engine* e,uint64_t key,int64_t value,
                     uint64_t expected,ple_state_entry* out) noexcept {
  return guarded(e,[&]()->plf_status {
    if (!key || !out || out->struct_size!=sizeof(*out))
      return PLF_INVALID_ARGUMENT;
    if (e->state==PLE_CREATED || e->state==PLE_STOPPED ||
        e->state==PLE_FAULTED) return PLF_INVALID_STATE;
    StateSlot* existing=nullptr;
    StateSlot* vacant=nullptr;
    for (auto& slot:e->states) {
      if (slot.key==key) { existing=&slot; break; }
      if (!slot.key && !vacant) vacant=&slot;
    }
    if (existing) {
      if (expected!=UINT64_MAX && expected!=existing->revision)
        return PLF_INVALID_STATE;
      if (existing->value==value) {
        *out={sizeof(*out),0,key,existing->revision,value};
        return PLF_OK;
      }
    } else {
      if (expected!=0 && expected!=UINT64_MAX) return PLF_INVALID_STATE;
      if (!vacant) return PLF_OUT_OF_MEMORY;
    }
    if (e->state_revision==UINT64_MAX) return PLF_INVALID_STATE;
    auto* slot=existing?existing:vacant;
    if (!existing) ++e->state_count;
    slot->key=key; slot->value=value; slot->revision=++e->state_revision;
    *out={sizeof(*out),0,key,slot->revision,value};
    return PLF_OK;
  });
}
plf_status state_get(ple_engine* e,uint64_t key,ple_state_entry* out) noexcept {
  return guarded(e,[&]()->plf_status {
    if (!key || !out || out->struct_size!=sizeof(*out))
      return PLF_INVALID_ARGUMENT;
    for (const auto& slot:e->states) if (slot.key==key) {
      *out={sizeof(*out),0,key,slot.revision,slot.value};
      return PLF_OK;
    }
    return PLF_NOT_FOUND;
  });
}
plf_status state_remove(ple_engine* e,uint64_t key,uint64_t expected) noexcept {
  return guarded(e,[&]()->plf_status {
    if (!key) return PLF_INVALID_ARGUMENT;
    if (e->state==PLE_CREATED || e->state==PLE_STOPPED ||
        e->state==PLE_FAULTED) return PLF_INVALID_STATE;
    for (auto& slot:e->states) if (slot.key==key) {
      if ((expected!=UINT64_MAX && expected!=slot.revision) ||
          e->state_revision==UINT64_MAX) return PLF_INVALID_STATE;
      slot={}; --e->state_count; ++e->state_revision;
      return PLF_OK;
    }
    return PLF_NOT_FOUND;
  });
}
plf_status route_add(ple_engine* e,const ple_route_rule* rule,uint64_t* out) noexcept {
  return guarded(e,[&]()->plf_status {
    if (!rule || !out || rule->struct_size!=sizeof(*rule) ||
        rule->reserved || rule->match_code>1 ||
        !(rule->kind_mask & 15u) || (rule->kind_mask & ~15u))
      return PLF_INVALID_ARGUMENT;
    if (e->state==PLE_CREATED || e->state==PLE_STOPPED ||
        e->state==PLE_FAULTED) return PLF_INVALID_STATE;
    if (e->next_route_id==UINT64_MAX) return PLF_INVALID_STATE;
    for (auto& slot:e->routes) if (!slot.id) {
      slot.id=++e->next_route_id; slot.rule=*rule;
      ++e->route_count; *out=slot.id; return PLF_OK;
    }
    return PLF_QUEUE_FULL;
  });
}
plf_status route_remove(ple_engine* e,uint64_t id) noexcept {
  return guarded(e,[&]()->plf_status {
    if (!id) return PLF_INVALID_ARGUMENT;
    if (e->state==PLE_CREATED || e->state==PLE_STOPPED ||
        e->state==PLE_FAULTED) return PLF_INVALID_STATE;
    RouteSlot* found=nullptr;
    for (auto& slot:e->routes) if (slot.id==id) { found=&slot; break; }
    if (!found) return PLF_NOT_FOUND;
    /* Stable compaction prevents delivery to a revoked route. No allocations. */
    uint32_t keep=0;
    const uint32_t original=e->depth;
    for (uint32_t i=0;i<original;++i) {
      const EventEnvelope item=e->ring[(e->head+i)%e->capacity];
      if (item.route_id==id) { ++e->purged_events; continue; }
      e->ring[(e->head+keep)%e->capacity]=item;
      ++keep;
    }
    e->depth=keep; *found={}; --e->route_count;
    return PLF_OK;
  });
}
plf_status pop_routed_event(ple_engine* e,ple_routed_event* out) noexcept {
  return guarded(e,[&]()->plf_status {
    if (!out || out->struct_size!=sizeof(*out)) return PLF_INVALID_ARGUMENT;
    if (e->state!=PLE_ACTIVE && e->state!=PLE_SUSPENDED)
      return PLF_INVALID_STATE;
    if (!e->depth) return PLF_NOT_FOUND;
    const auto& item=e->ring[e->head];
    ple_routed_event data{};
    data.struct_size=sizeof(data); data.route_id=item.route_id;
    data.event_sequence=item.event_sequence; data.event=item.event;
    *out=data;
    e->head=(e->head+1)%e->capacity; --e->depth;
    return PLF_OK;
  });
}
plf_status kernel_snapshot(ple_engine* e,ple_kernel_snapshot* out) noexcept {
  return guarded(e,[&]()->plf_status {
    if (!out || out->struct_size!=sizeof(*out)) return PLF_INVALID_ARGUMENT;
    ple_kernel_snapshot data{};
    data.struct_size=sizeof(data);
    data.session_generation=e->session_generation;
    data.lifecycle_revision=e->lifecycle_revision;
    data.state_revision=e->state_revision;
    data.state_count=e->state_count; data.route_count=e->route_count;
    data.routed_events=e->routed_events; data.purged_events=e->purged_events;
    data.last_event_sequence=e->event_sequence;
    fill_timeline(e,&data.timeline);
    *out=data; return PLF_OK;
  });
}

const ple_api_v1 api{
  sizeof(ple_api_v1),PLE_ABI_MAJOR,PLE_ABI_MINOR,
  create,destroy_checked,prepare,attach_surface,detach_surface,activate,
  suspend,resume,stop,report_fault,recover,begin_frame,end_frame,
  push_event,pop_event,snapshot,
  cancel_frame,timeline_step,timeline_snapshot,state_put,state_get,state_remove,
  route_add,route_remove,pop_routed_event,kernel_snapshot
};
} // namespace
extern "C" const ple_api_v1* ple_get_api(uint32_t major,uint32_t minor) {
  return major==PLE_ABI_MAJOR && minor<=PLE_ABI_MINOR?&api:nullptr;
}
