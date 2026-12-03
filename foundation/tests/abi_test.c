#include "foundation/abi/postlain_foundation.h"
#include <stdio.h>
#include <stdlib.h>
#define CHECK(x) do { if (!(x)) { fprintf(stderr, "CHECK failed: %s:%d: %s\n", __FILE__, __LINE__, #x); abort(); } } while(0)
#include <stdint.h>
#include <string.h>

static plf_string_view sv(const char* s) { plf_string_view x = {s, strlen(s)}; return x; }
static void count_event(void* user, const plf_event* event) { (void)event; ++*(int*)user; }
static void count_task(void* user) { ++*(int*)user; }
static void count_log(void* user, const plf_log_record* record) {
    CHECK(record->level == 2);
    CHECK(record->category.size == 6);
    CHECK(record->message.size == 4);
    ++*(int*)user;
}
int main(void) {
    const plf_api_v1* api = plf_get_api(PLF_ABI_MAJOR, 0);
    CHECK(api && api->major == 1 && api->minor == 0 && api->struct_size == sizeof(plf_api_v1));
    CHECK(plf_get_api(2, 0) == 0 && plf_get_api(1, 1) == 0);
    CHECK(api->context_create(0) == PLF_INVALID_ARGUMENT);
    plf_context* ctx = 0;
    CHECK(api->context_create(&ctx) == PLF_OK && ctx);
    CHECK(api->config_set(ctx, sv("mode"), sv("console")) == PLF_OK);
    size_t needed = 0;
    CHECK(api->config_get(ctx, sv("mode"), 0, 0, &needed) == PLF_BUFFER_TOO_SMALL && needed == 8);
    char tiny[2];
    CHECK(api->config_get(ctx, sv("mode"), tiny, sizeof(tiny), &needed) == PLF_BUFFER_TOO_SMALL);
    char value[8];
    CHECK(api->config_get(ctx, sv("mode"), value, sizeof(value), &needed) == PLF_OK);
    CHECK(strcmp(value, "console") == 0);
    CHECK(api->config_get(ctx, sv("missing"), value, sizeof(value), &needed) == PLF_NOT_FOUND);
    int service = 99; void* found = 0;
    CHECK(api->service_register(ctx, sv("display"), &service) == PLF_OK);
    CHECK(api->service_register(ctx, sv("display"), &service) == PLF_ALREADY_EXISTS);
    CHECK(api->service_lookup(ctx, sv("display"), &found) == PLF_OK && found == &service);
    CHECK(api->service_unregister(ctx, sv("display")) == PLF_OK);
    CHECK(api->service_lookup(ctx, sv("display"), &found) == PLF_NOT_FOUND && found == 0);
    int events = 0; uint64_t id = 0;
    CHECK(api->event_subscribe(ctx, 12, count_event, &events, &id) == PLF_OK && id);
    plf_event event = {12, "payload", 7};
    CHECK(api->event_publish(ctx, &event) == PLF_OK && events == 1);
    CHECK(api->event_unsubscribe(ctx, id) == PLF_OK);
    CHECK(api->event_publish(ctx, &event) == PLF_OK && events == 1);
    int tasks = 0;
    CHECK(api->task_submit(ctx, count_task, &tasks) == PLF_OK);
    CHECK(api->task_wait_idle(ctx) == PLF_OK && tasks == 1);
    int logs = 0;
    CHECK(api->logger_set(ctx, count_log, &logs) == PLF_OK);
    plf_log_record record = {2, sv("system"), sv("boot")};
    CHECK(api->log_emit(ctx, &record) == PLF_OK && logs == 1);
    CHECK(strcmp(api->status_name(PLF_NOT_FOUND), "not_found") == 0);
    void* allocation = 0;
    CHECK(api->buffer_allocate(16, &allocation) == PLF_OK && allocation);
    api->buffer_release(allocation);
    api->context_destroy(ctx);
    return 0;
}
