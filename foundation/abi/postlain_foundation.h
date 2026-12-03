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
    PLF_INTERNAL_ERROR = 9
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

enum { PLF_ABI_MAJOR = 1, PLF_ABI_MINOR = 0, PLF_MAX_PENDING_TASKS = 256 };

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
} plf_api_v1;

/* Returns NULL if major does not match or requested minor is newer than provider. */
PLF_PUBLIC const plf_api_v1* plf_get_api(uint32_t requested_major, uint32_t min_minor);

#ifdef __cplusplus
}
#endif
#endif
