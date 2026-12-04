#include "experience/abi/postlain_experience.h"
#include <atomic>
#include <cstdint>
#include <new>
#include <thread>
#include <utility>

struct ple_engine {
  std::atomic_flag gate = ATOMIC_FLAG_INIT;
  const std::thread::id owner = std::this_thread::get_id();
  plp_host* platform = nullptr; /* borrowed, never destroyed */
  ple_state state = PLE_CREATED;
  ple_event* ring = nullptr; /* allocated exactly once */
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
plf_status create(const ple_create_options* o,ple_engine** out) noexcept {
  if (!out) return PLF_INVALID_ARGUMENT;
  *out=nullptr;
  if (!o || o->struct_size!=sizeof(*o) || !o->platform_host ||
      o->event_capacity==0 || o->event_capacity>PLE_MAX_EVENTS ||
      o->reserved[0] || o->reserved[1]) return PLF_INVALID_ARGUMENT;
  const uint64_t required=sizeof(ple_engine)+
      static_cast<uint64_t>(o->event_capacity)*sizeof(ple_event);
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
  e->ring=new(std::nothrow) ple_event[o->event_capacity]{};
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
    e->state=PLE_READY; return PLF_OK;
  });
}
plf_status attach_surface(ple_engine* e,const ple_surface* s) noexcept {
  return guarded(e,[&]()->plf_status {
    if (!s || s->struct_size!=sizeof(*s) || s->reserved || !s->native_surface ||
        !s->width || !s->height || !s->generation) return PLF_INVALID_ARGUMENT;
    if (e->state!=PLE_READY && e->state!=PLE_ACTIVE &&
        e->state!=PLE_SUSPENDED) return PLF_INVALID_STATE;
    if (s->generation<=e->generation) return PLF_INVALID_STATE;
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
    abort_frame(e); clear_events(e);
    e->has_surface=false; e->width=0; e->height=0;
    if (e->state==PLE_ACTIVE) e->state=PLE_SUSPENDED;
    return PLF_OK;
  });
}
plf_status activate(ple_engine* e) noexcept {
  return guarded(e,[&]()->plf_status {
    if (e->state!=PLE_READY || !e->has_surface) return PLF_INVALID_STATE;
    e->state=PLE_ACTIVE; return PLF_OK;
  });
}
plf_status suspend(ple_engine* e) noexcept {
  return guarded(e,[&]()->plf_status {
    if (e->state!=PLE_ACTIVE || e->in_frame) return PLF_INVALID_STATE;
    e->state=PLE_SUSPENDED; return PLF_OK;
  });
}
plf_status resume(ple_engine* e) noexcept {
  return guarded(e,[&]()->plf_status {
    if (e->state!=PLE_SUSPENDED || !e->has_surface) return PLF_INVALID_STATE;
    e->state=PLE_ACTIVE; return PLF_OK;
  });
}
plf_status stop(ple_engine* e) noexcept {
  return guarded(e,[&]()->plf_status {
    abort_frame(e); clear_events(e);
    e->has_surface=false; e->width=0; e->height=0;
    e->state=PLE_STOPPED; return PLF_OK;
  });
}
plf_status report_fault(ple_engine* e) noexcept {
  return guarded(e,[&]()->plf_status {
    if (e->state!=PLE_READY && e->state!=PLE_ACTIVE &&
        e->state!=PLE_SUSPENDED) return PLF_INVALID_STATE;
    abort_frame(e); clear_events(e);
    ++e->faults; e->state=PLE_FAULTED; return PLF_OK;
  });
}
plf_status recover(ple_engine* e) noexcept {
  return guarded(e,[&]()->plf_status {
    if (e->state!=PLE_FAULTED) return PLF_INVALID_STATE;
    /* Force a new host surface generation after GPU-side recovery. */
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
    e->in_frame=true; e->last_clock=ns;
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
    if (e->state!=PLE_ACTIVE || !e->in_frame ||
        t->sequence!=e->open_seq || t->surface_generation!=e->open_gen ||
        t->started_ns!=e->open_time ||
        t->deadline_ns!=(e->frame_budget?e->open_time+e->frame_budget:0))
      return PLF_INVALID_STATE;
    if (ns<e->open_time || ns<e->last_clock) return PLF_INVALID_ARGUMENT;
    const uint64_t duration=ns-e->open_time;
    e->last_clock=ns; e->last_frame=duration;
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
    e->ring[(e->head+e->depth)%e->capacity]=*event;
    ++e->depth; ++e->accepted; e->last_event_clock=event->timestamp_ns;
    return PLF_OK;
  });
}
plf_status pop_event(ple_engine* e,ple_event* out) noexcept {
  return guarded(e,[&]()->plf_status {
    if (!out || out->struct_size!=sizeof(*out)) return PLF_INVALID_ARGUMENT;
    if (e->state!=PLE_ACTIVE && e->state!=PLE_SUSPENDED)
      return PLF_INVALID_STATE;
    if (!e->depth) return PLF_NOT_FOUND;
    *out=e->ring[e->head]; e->head=(e->head+1)%e->capacity;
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
const ple_api_v1 api{
  sizeof(ple_api_v1),PLE_ABI_MAJOR,PLE_ABI_MINOR,
  create,destroy_checked,prepare,attach_surface,detach_surface,activate,
  suspend,resume,stop,report_fault,recover,begin_frame,end_frame,
  push_event,pop_event,snapshot
};
} // namespace
extern "C" const ple_api_v1* ple_get_api(uint32_t major,uint32_t minor) {
  return major==PLE_ABI_MAJOR && minor<=PLE_ABI_MINOR?&api:nullptr;
}
