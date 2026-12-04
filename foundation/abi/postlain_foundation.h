#ifndef POSTLAIN_FOUNDATION_ABI_H
#define POSTLAIN_FOUNDATION_ABI_H

/* POSTLAIN Foundation: versioned native C ABI, C99 compatible.
 * Functions taking a context require exclusive external ownership during destroy.
 * All string views and event payloads are borrowed for the duration of a call.
 */
#include <stddef.h>
#include <stdint.h>

#if defined(_WIN32) && defined(PLF_SHARED)
#  if defined(PLF_BUILDING)
#    define PLF_PUBLIC __declspec(dllexport)
#  else
#    define PLF_PUBLIC __declspec(dllimport)
#  endif
#elif defined(__GNUC__) && defined(PLF_SHARED)
#  define PLF_PUBLIC __attribute__((visibility("default")))
#else
#  define PLF_PUBLIC
#endif

#ifdef __cplusplus
extern "C" {
#endif

typedef struct plf_context plf_context;

typedef uint32_t plf_status;
enum {
    PLF_OK = 0,
    PLF_INVALID_ARGUMENT = 1,
    PLF_OUT_OF_MEMORY = 2,
    PLF_NOT_FOUND = 3,
    PLF_ALREADY_EXISTS = 4,
    PLF_BUFFER_TOO_SMALL = 5,
    PLF_SHUTTING_DOWN = 6,
    PLF_QUEUE_FULL = 7,
    PLF_INVALID_STATE = 8,
    PLF_INTERNAL_ERROR = 9,
    PLF_CANCELLED = 10,
    PLF_TASK_FAILED = 11,
    PLF_INCOMPATIBLE_SCHEMA = 12,
    PLF_INCOMPATIBLE_SERVICE = 13,
    PLF_INCOMPATIBLE_TYPE = 14,
    PLF_TIMEOUT = 15
};

typedef struct plf_string_view {
    const char* data;
    size_t size;
} plf_string_view;

typedef struct plf_event {
    uint64_t type;
    const void* data;
    size_t size;
} plf_event;

typedef void (*plf_event_handler)(void* user, const plf_event* event);
typedef void (*plf_task_handler)(void* user);

typedef struct plf_log_record {
    uint32_t level;
    plf_string_view category;
    plf_string_view message;
} plf_log_record;
typedef void (*plf_log_handler)(void* user, const plf_log_record* record);

/* ABI 1.1 appends to the frozen ABI 1.0 table.
 * Cancellation removes pending tasks only: running callbacks are not interrupted.
 * Tracked task records must be released by the caller after completion.
 */
typedef uint32_t plf_task_state;
enum {
    PLF_TASK_PENDING = 0,
    PLF_TASK_RUNNING = 1,
    PLF_TASK_DONE = 2,
    PLF_TASK_ERROR = 3,
    PLF_TASK_CANCELLED = 4
};
typedef plf_status (*plf_task_handler_ex)(void* user);
typedef struct plf_typed_event {
    uint64_t type;
    uint32_t schema_major;
    uint32_t schema_minor;
    const void* data;
    size_t size;
} plf_typed_event;
/* ABI 1.2 portable scalar values and cooperative cancellation. */
typedef uint32_t plf_config_kind;
enum { PLF_CONFIG_BOOL = 1, PLF_CONFIG_I64 = 2, PLF_CONFIG_F64 = 3 };
typedef struct plf_config_value {
    plf_config_kind kind;
    uint32_t reserved;
    union { uint64_t boolean; int64_t i64; double f64; } data;
} plf_config_value;
typedef plf_status (*plf_task_handler_coop)(void* user, plf_context* ctx, uint64_t task_id);
/* ABI 1.3: advanced execution is opt-in, the default remains one FIFO worker. */
typedef struct plf_context_options {
    uint32_t struct_size;
    uint32_t worker_count;
    uint32_t max_pending_tasks;
    uint32_t max_tracked_tasks;
} plf_context_options;
/* ABI 1.4: opt-in portable workload budget; never preempts running tasks.
 * fairness_quantum=0 preserves strict priority of existing ABIs. */
typedef struct plf_runtime_policy {
    uint32_t struct_size;
    uint32_t worker_limit;
    uint32_t idle_min_ms;
    uint32_t idle_max_ms;
    uint32_t max_pending_tasks;
    uint32_t max_tracked_tasks;
    uint32_t fairness_quantum;
    uint32_t flags; /* 1=enable metrics; all other bits reserved */
} plf_runtime_policy;
enum { PLF_RUNTIME_METRICS_ENABLE = 1 };
/* ABI 1.5: explicit portable resource lifecycle and safe compaction. */
typedef uint32_t plf_lifecycle_state;
enum {
    PLF_LIFECYCLE_DORMANT = 0,
    PLF_LIFECYCLE_ACTIVATING = 1,
    PLF_LIFECYCLE_ACTIVE = 2,
    PLF_LIFECYCLE_COOLDOWN = 3,
    PLF_LIFECYCLE_QUIESCENT = 4,
    PLF_LIFECYCLE_STOPPING = 5
};
enum {
    PLF_TRIM_WORKERS = 1,
    PLF_TRIM_TASK_QUEUE = 2,
    PLF_TRIM_EMPTY_MAPS = 4,
    PLF_TRIM_ALL = 7
};
typedef struct plf_lifecycle_snapshot {
    uint32_t struct_size;
    plf_lifecycle_state state;
    uint32_t worker_storage_allocated;
    uint32_t reserved;
    uint64_t live_workers;
} plf_lifecycle_snapshot;
/* ABI 1.6: caller-owned, single-thread scratch arena. Returned memory is
 * invalidated by arena_reset or arena_destroy; never pass it to buffer_release.
 * Supports 1..4096-byte power-of-two alignment, never grows automatically.
 */
typedef struct plf_arena plf_arena;
typedef struct plf_arena_stats {
    uint32_t struct_size;
    uint32_t reserved;
    uint64_t capacity_bytes;
    uint64_t used_bytes;
} plf_arena_stats;
typedef struct plf_runtime_metrics {
    uint32_t struct_size;
    uint32_t reserved;
    uint64_t submitted_tasks;
    uint64_t completed_tasks;
    uint64_t rejected_tasks;
    uint64_t cancelled_tasks;
    uint64_t failed_tasks;
    uint64_t workers_started;
    uint64_t workers_retired;
    uint64_t peak_pending_tasks;
    uint64_t peak_running_tasks;
} plf_runtime_metrics;
typedef struct plf_runtime_stats {
    uint32_t struct_size;
    uint32_t worker_count;
    uint64_t pending_tasks;
    uint64_t running_tasks;
    uint64_t tracked_tasks;
    uint64_t subscriptions;
    uint64_t event_callbacks_inflight;
    uint64_t log_callbacks_inflight;
} plf_runtime_stats;
enum {
    PLF_ABI_MAJOR = 1, PLF_ABI_MINOR = 6,
    PLF_MAX_PENDING_TASKS = 256, PLF_MAX_TRACKED_TASKS = 512,
    PLF_MAX_WORKERS = 16, PLF_MAX_CONFIGURED_PENDING_TASKS = 4096,
    PLF_MAX_CONFIGURED_TRACKED_TASKS = 8192
};

typedef struct plf_api_v1 {
    uint32_t struct_size; /* sizeof(plf_api_v1) as compiled by provider */
    uint32_t major;
    uint32_t minor;
    plf_status (*context_create)(plf_context** out);
    void (*context_destroy)(plf_context* ctx); /* drains queued tasks; never call from callback */
    plf_status (*buffer_allocate)(size_t bytes, void** out); /* free with buffer_release */
    void (*buffer_release)(void* ptr);
    plf_status (*config_set)(plf_context* ctx, plf_string_view key, plf_string_view value);
    plf_status (*config_get)(plf_context* ctx, plf_string_view key, char* out, size_t capacity, size_t* required);
    plf_status (*service_register)(plf_context* ctx, plf_string_view key, void* instance);
    plf_status (*service_lookup)(plf_context* ctx, plf_string_view key, void** out);
    plf_status (*service_unregister)(plf_context* ctx, plf_string_view key);
    plf_status (*event_subscribe)(plf_context* ctx, uint64_t type, plf_event_handler handler, void* user, uint64_t* subscription);
    plf_status (*event_unsubscribe)(plf_context* ctx, uint64_t subscription);
    plf_status (*event_publish)(plf_context* ctx, const plf_event* event);
    plf_status (*task_submit)(plf_context* ctx, plf_task_handler handler, void* user);
    plf_status (*task_wait_idle)(plf_context* ctx); /* do not call from its worker thread */
    plf_status (*logger_set)(plf_context* ctx, plf_log_handler handler, void* user);
    plf_status (*log_emit)(plf_context* ctx, const plf_log_record* record);
    const char* (*status_name)(plf_status status); /* immutable static English label */
    /* ABI 1.1 appended members: never reorder the original v1.0 prefix. */
    plf_status (*task_submit_ex)(plf_context*, plf_task_handler_ex, void*, uint64_t* task_id);
    plf_status (*task_cancel)(plf_context*, uint64_t task_id);
    plf_status (*task_get)(plf_context*, uint64_t task_id, plf_task_state*, plf_status* result);
    plf_status (*task_wait)(plf_context*, uint64_t task_id, plf_status* result);
    plf_status (*task_release)(plf_context*, uint64_t task_id);
    plf_status (*event_schema_register)(plf_context*, uint64_t type, uint32_t major,
                                        uint32_t minor, size_t payload_size);
    plf_status (*event_publish_typed)(plf_context*, const plf_typed_event*);
    plf_status (*config_erase)(plf_context*, plf_string_view key);
    /* ABI 1.2: append-only. Borrowed services must outlive active loans. */
    plf_status (*config_set_typed)(plf_context*, plf_string_view, const plf_config_value*);
    plf_status (*config_get_typed)(plf_context*, plf_string_view, plf_config_value*);
    plf_status (*service_register_versioned)(plf_context*, plf_string_view, void*, uint32_t major, uint32_t minor);
    plf_status (*service_acquire)(plf_context*, plf_string_view, uint32_t major, uint32_t min_minor, void**, uint64_t* loan);
    plf_status (*service_release)(plf_context*, uint64_t loan);
    plf_status (*service_unregister_versioned)(plf_context*, plf_string_view);
    plf_status (*task_submit_cooperative)(plf_context*, plf_task_handler_coop, void*, uint64_t* task_id);
    plf_status (*task_cancel_request)(plf_context*, uint64_t task_id);
    plf_status (*task_cancel_requested)(plf_context*, uint64_t task_id, uint32_t* requested);
    plf_status (*event_unsubscribe_wait)(plf_context*, uint64_t subscription);
    plf_status (*logger_clear_wait)(plf_context*);
    /* ABI 1.3 appends. Caller-selected parallelism and capacity remain bounded.
     * Priority 0–3 changes queued tracked-task order, never preempts running work.
     * Timeout returns PLF_TIMEOUT and does not cancel tasks.
     */
    plf_status (*context_create_ex)(const plf_context_options*, plf_context**);
    plf_status (*task_submit_priority)(plf_context*, plf_task_handler_ex, void*,
                                       uint32_t priority, uint64_t* task_id);
    plf_status (*task_wait_for)(plf_context*, uint64_t task_id, uint32_t timeout_ms,
                                plf_status* result);
    plf_status (*task_wait_idle_for)(plf_context*, uint32_t timeout_ms);
    plf_status (*runtime_stats)(plf_context*, plf_runtime_stats*);
    /* ABI 1.4: per-context limits never exceed context creation bounds. */
    plf_status (*runtime_policy_apply)(plf_context*, const plf_runtime_policy*);
    plf_status (*runtime_metrics)(plf_context*, plf_runtime_metrics*);
    /* ABI 1.5: snapshots are on demand; trim is explicit and only succeeds
     * when no task/callback is in flight and all workers have retired.
     * Tracked results and user-owned config/services are never discarded. */
    plf_status (*runtime_lifecycle)(plf_context*, plf_lifecycle_snapshot*);
    plf_status (*runtime_trim)(plf_context*, uint32_t flags);
    /* ABI 1.6: optional bounded allocation reuse without global pools. */
    plf_status (*arena_create)(size_t capacity_bytes, plf_arena**);
    plf_status (*arena_allocate)(plf_arena*, size_t bytes, size_t alignment, void**);
    plf_status (*arena_reset)(plf_arena*);
    plf_status (*arena_stats)(plf_arena*, plf_arena_stats*);
    void (*arena_destroy)(plf_arena*);
} plf_api_v1;

/* Returned table lives for the process lifetime. A consumer must check minor
 * and struct_size before reading appended function pointers.
 * External owners synchronize context destruction, task_release vs task_wait,
 * borrowed registry pointers and callback user lifetime.
 * Do not destroy a context from a callback or worker.
 * Running callbacks cannot be forcibly cancelled. Legacy callback exceptions
 * are translated into a structured error log if a logger was installed.
 */
/* Returns NULL if major does not match or requested minor is newer than provider. */
PLF_PUBLIC const plf_api_v1* plf_get_api(uint32_t requested_major, uint32_t min_minor);

#ifdef __cplusplus
}
#endif
#endif
