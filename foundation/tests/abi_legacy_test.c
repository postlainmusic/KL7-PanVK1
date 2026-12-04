/* Frozen ABI v1.0 consumer snapshot. Deliberately does not include the new
 * postlain_foundation.h: this translation unit must compile as a legacy client.
 */
#include <stddef.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
typedef struct plf_context plf_context;
typedef uint32_t plf_status;
typedef struct plf_string_view { const char* data; size_t size; } plf_string_view;
typedef struct plf_event { uint64_t type; const void* data; size_t size; } plf_event;
typedef void (*plf_event_handler)(void*, const plf_event*);
typedef void (*plf_task_handler)(void*);
typedef struct plf_log_record {
    uint32_t level;
    plf_string_view category;
    plf_string_view message;
} plf_log_record;
typedef void (*plf_log_handler)(void*, const plf_log_record*);
typedef struct plf_api_v1 {
    uint32_t struct_size;
    uint32_t major;
    uint32_t minor;
    plf_status (*context_create)(plf_context**);
    void (*context_destroy)(plf_context*);
    plf_status (*buffer_allocate)(size_t, void**);
    void (*buffer_release)(void*);
    plf_status (*config_set)(plf_context*, plf_string_view, plf_string_view);
    plf_status (*config_get)(plf_context*, plf_string_view, char*, size_t, size_t*);
    plf_status (*service_register)(plf_context*, plf_string_view, void*);
    plf_status (*service_lookup)(plf_context*, plf_string_view, void**);
    plf_status (*service_unregister)(plf_context*, plf_string_view);
    plf_status (*event_subscribe)(plf_context*, uint64_t, plf_event_handler, void*, uint64_t*);
    plf_status (*event_unsubscribe)(plf_context*, uint64_t);
    plf_status (*event_publish)(plf_context*, const plf_event*);
    plf_status (*task_submit)(plf_context*, plf_task_handler, void*);
    plf_status (*task_wait_idle)(plf_context*);
    plf_status (*logger_set)(plf_context*, plf_log_handler, void*);
    plf_status (*log_emit)(plf_context*, const plf_log_record*);
    const char* (*status_name)(plf_status);
} plf_api_v1;
#ifdef __cplusplus
extern "C" {
#endif
extern const plf_api_v1* plf_get_api(uint32_t, uint32_t);
#ifdef __cplusplus
}
#endif
#define CHECK(x) do { if (!(x)) { fprintf(stderr,"legacy ABI failure: %s:%d\n", __FILE__,__LINE__); abort(); } } while (0)
static plf_string_view sv(const char* s) {
    plf_string_view v = {s, strlen(s)};
    return v;
}
int main(void) {
    const plf_api_v1* api = plf_get_api(1, 0);
    CHECK(api && api->major == 1 && api->minor == 0);
    CHECK(api->struct_size == sizeof(plf_api_v1));
    plf_context* ctx = 0;
    CHECK(api->context_create(&ctx) == 0 && ctx);
    CHECK(api->config_set(ctx, sv("legacy"), sv("ok")) == 0);
    char out[8] = {0};
    size_t required = 0;
    CHECK(api->config_get(ctx, sv("legacy"), out, sizeof out, &required) == 0);
    CHECK(strcmp(out, "ok") == 0 && required == 3);
    CHECK(strcmp(api->status_name(0), "ok") == 0);
    api->context_destroy(ctx);
    return 0;
}
