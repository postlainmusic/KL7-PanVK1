#ifndef POSTLAIN_EXPERIENCE_ABI_H
#define POSTLAIN_EXPERIENCE_ABI_H
/* Experience contract C99 ABI 1.0. Caller owns Platform host and native surface.
 * All instance operations are owner-thread-only, non-reentrant, and externally
 * serialized with destruction. No foreign GPU resources are accessed or freed.
 */
#include "platform/abi/postlain_platform.h"
#include <stdint.h>
#include <stddef.h>
#ifdef __cplusplus
extern "C" {
#endif
enum { PLE_ABI_MAJOR=1, PLE_ABI_MINOR=1, PLE_MAX_EVENTS=4096 };
typedef struct ple_engine ple_engine;
typedef uint32_t ple_state;
enum { PLE_CREATED=0, PLE_READY=1, PLE_ACTIVE=2, PLE_SUSPENDED=3,
       PLE_STOPPED=4, PLE_FAULTED=5 };
typedef struct ple_create_options {
  uint32_t struct_size;
  uint32_t event_capacity; /* 1..PLE_MAX_EVENTS, fixed at create */
  uint64_t frame_budget_ns; /* 0 disables deadline miss accounting */
  uint64_t memory_budget_bytes; /* EE-owned allocations only */
  plp_host* platform_host; /* borrowed; destroy EE before Platform */
  uint64_t reserved[2];
} ple_create_options;
typedef struct ple_surface {
  uint32_t struct_size;
  uint32_t width, height, reserved;
  uint64_t generation; /* strictly increasing, nonzero */
  void* native_surface; /* borrowed; NEVER dereferenced by EE */
} ple_surface;
typedef struct ple_frame_token {
  uint32_t struct_size, reserved;
  uint64_t sequence, surface_generation, started_ns, deadline_ns;
} ple_frame_token;
typedef uint32_t ple_event_kind;
enum { PLE_EVENT_KEY=1, PLE_EVENT_POINTER=2, PLE_EVENT_GAMEPAD=3, PLE_EVENT_SYSTEM=4 };
typedef struct ple_event {
  uint32_t struct_size, kind, code, reserved;
  uint64_t surface_generation, timestamp_ns;
  int64_t value;
} ple_event;
typedef struct ple_snapshot {
  uint32_t struct_size;
  ple_state state;
  uint32_t has_surface, queued_events, event_capacity, reserved;
  uint64_t surface_generation, owned_bytes, memory_budget_bytes, frame_budget_ns;
  uint64_t frames_started, frames_completed, frames_aborted, frame_deadline_misses;
  uint64_t last_frame_ns, max_frame_ns, events_accepted, events_rejected, faults;
} ple_snapshot;

/* ABI 1.1 Experience Kernel
 * One host-monotonic nanosecond clock shared by frame accounting and explicit
 * timeline_step. Idle/suspended time is tracked separately from active time.
 * Event timestamps stay input-source-local; the kernel routes only owner-thread
 * admitted events. Legacy ABI 1.0 remains behaviorally compatible.
 */
enum { PLE_MAX_STATE_SLOTS=64, PLE_MAX_ROUTES=16, PLE_ROUTE_ANY_CODE=0 };
typedef struct ple_timeline_snapshot {
  uint32_t struct_size, reserved;
  uint64_t session_generation, lifecycle_revision, now_ns;
  uint64_t active_ns, paused_ns, idle_ns, sequence;
  uint64_t current_frame_sequence;
} ple_timeline_snapshot;
/* key != 0; record revision increases per state mutation within an engine.
 * expected_revision=UINT64_MAX: unconditional; 0: create-only; otherwise CAS.
 * A missing key is NOT_FOUND; table saturation is OUT_OF_MEMORY.
 */
typedef struct ple_state_entry {
  uint32_t struct_size, reserved;
  uint64_t key, revision;
  int64_t value;
} ple_state_entry;
/* kind_mask bits correspond to 1u << (PLE_EVENT_* - 1).
 * If match_code=0, code is ignored. Higher priority first; ties use oldest id.
 * route_id=0 is the fallback target when no rule matches.
 */
typedef struct ple_route_rule {
  uint32_t struct_size, kind_mask, code, match_code;
  uint32_t priority, reserved;
} ple_route_rule;
typedef struct ple_routed_event {
  uint32_t struct_size, reserved;
  uint64_t route_id, event_sequence;
  ple_event event;
} ple_routed_event;
/* All counters process-lifetime, except timeline which resets on prepare.
 * STOPPED clears states/rules; FAULTED preserves them for explicit recovery.
 */
typedef struct ple_kernel_snapshot {
  uint32_t struct_size, reserved;
  uint64_t session_generation, lifecycle_revision, state_revision;
  uint32_t state_count, route_count;
  uint64_t routed_events, purged_events, last_event_sequence;
  ple_timeline_snapshot timeline;
} ple_kernel_snapshot;

typedef struct ple_api_v1 {
  uint32_t struct_size, major, minor;
  plf_status (*create)(const ple_create_options*,ple_engine**);
  plf_status (*destroy_checked)(ple_engine**);
  plf_status (*prepare)(ple_engine*);
  plf_status (*attach_surface)(ple_engine*,const ple_surface*);
  plf_status (*detach_surface)(ple_engine*);
  plf_status (*activate)(ple_engine*);
  plf_status (*suspend)(ple_engine*);
  plf_status (*resume)(ple_engine*);
  plf_status (*stop)(ple_engine*);
  plf_status (*report_fault)(ple_engine*);
  plf_status (*recover)(ple_engine*);
  plf_status (*begin_frame)(ple_engine*,uint64_t,ple_frame_token*);
  plf_status (*end_frame)(ple_engine*,const ple_frame_token*,uint64_t);
  plf_status (*push_event)(ple_engine*,const ple_event*);
  plf_status (*pop_event)(ple_engine*,ple_event*);
  plf_status (*snapshot)(ple_engine*,ple_snapshot*);
  /* ABI 1.1 suffix, never reorder or change the above 1.0 prefix. */
  plf_status (*cancel_frame)(ple_engine*,const ple_frame_token*);
  plf_status (*timeline_step)(ple_engine*,uint64_t,struct ple_timeline_snapshot*);
  plf_status (*timeline_snapshot)(ple_engine*,struct ple_timeline_snapshot*);
  plf_status (*state_put)(ple_engine*,uint64_t,int64_t,uint64_t,struct ple_state_entry*);
  plf_status (*state_get)(ple_engine*,uint64_t,struct ple_state_entry*);
  plf_status (*state_remove)(ple_engine*,uint64_t,uint64_t);
  plf_status (*route_add)(ple_engine*,const struct ple_route_rule*,uint64_t*);
  plf_status (*route_remove)(ple_engine*,uint64_t);
  plf_status (*pop_routed_event)(ple_engine*,struct ple_routed_event*);
  plf_status (*kernel_snapshot)(ple_engine*,struct ple_kernel_snapshot*);
} ple_api_v1;
/* Process-lifetime static API table. ABI 1.1 appends kernel interfaces.
 * Request major 1, minimum minor <= provider minor; inspect struct_size.
 * Functions return Foundation plf_status; no C++ exception crosses ABI.
 */
const ple_api_v1* ple_get_api(uint32_t requested_major,uint32_t minimum_minor);
#ifdef __cplusplus
}
#endif
#endif
