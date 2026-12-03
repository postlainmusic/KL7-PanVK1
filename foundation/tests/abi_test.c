#include "foundation/abi/postlain_foundation.h"
#include <stdio.h>
#include <stdlib.h>
#define CHECK(x) do { if (!(x)) { fprintf(stderr, "CHECK failed: %s:%d: %s\n", __FILE__, __LINE__, #x); abort(); } } while(0)
#include <stdint.h>
#include <stddef.h>
#include <string.h>

static plf_string_view sv(const char* s) { plf_string_view x = {s, strlen(s)}; return x; }
static plf_status task_ok(void* user) { ++*(int*)user; return PLF_OK; }
static plf_status task_fail(void* user) { (void)user; return PLF_TASK_FAILED; }
static void count_event(void* user, const plf_event* event) { (void)event; ++*(int*)user; }
static void count_task(void* user) { ++*(int*)user; }
static void count_log(void* user, const plf_log_record* record) {
    if (record->level == 2) {
        CHECK(record->category.size == 6);
        CHECK(record->message.size == 4);
    } else {
        CHECK(record->level == 3);
        CHECK(record->category.size == 15);
        CHECK(memcmp(record->category.data, "foundation.task", 15) == 0);
        CHECK(record->message.size == 11);
        CHECK(memcmp(record->message.data, "task_failed", 11) == 0);
    }
    ++*(int*)user;
}
int main(void) {
    const plf_api_v1* api = plf_get_api(PLF_ABI_MAJOR, 1);
    CHECK(api && api->major == 1 && api->minor == 1 &&
          api->struct_size == offsetof(plf_api_v1, config_set_typed));
    CHECK(plf_get_api(2, 0) == 0 && plf_get_api(1, 7) == 0);
    CHECK(plf_get_api(1, 2) && plf_get_api(1, 2)->minor == 2 &&
          plf_get_api(1, 2)->struct_size == offsetof(plf_api_v1, context_create_ex));
    CHECK(plf_get_api(1, 2)->context_create_ex == 0);
    CHECK(plf_get_api(1, 3)->struct_size == offsetof(plf_api_v1, runtime_policy_apply));
    CHECK(plf_get_api(1, 3)->runtime_policy_apply == 0);
    CHECK(plf_get_api(1, 4)->struct_size == offsetof(plf_api_v1, runtime_lifecycle));
    CHECK(plf_get_api(1, 4)->runtime_lifecycle == 0);
    CHECK(plf_get_api(1, 5)->struct_size == offsetof(plf_api_v1, arena_create));
    CHECK(plf_get_api(1, 5)->arena_create == 0);
    CHECK(plf_get_api(1, 6)->struct_size == sizeof(plf_api_v1));
    CHECK(api->config_set_typed == 0);
    const plf_api_v1* old = plf_get_api(1, 0);
    CHECK(old && old != api && old->minor == 0);
    CHECK(old->struct_size == offsetof(plf_api_v1, task_submit_ex));
    CHECK(old->task_submit_ex == 0);
    CHECK(old->context_create == api->context_create);
    CHECK(offsetof(plf_api_v1, task_submit_ex) >= sizeof(uint32_t) * 3);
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
    CHECK(api->config_erase(ctx, sv("mode")) == PLF_OK);
    CHECK(api->config_get(ctx, sv("mode"), value, sizeof(value), &needed) == PLF_NOT_FOUND);
    CHECK(api->event_schema_register(ctx, 55, 1, 2, 3) == PLF_OK);
    CHECK(api->event_schema_register(ctx, 55, 1, 2, 3) == PLF_ALREADY_EXISTS);
    plf_typed_event typed = {55, 1, 2, "abc", 3};
    CHECK(api->event_publish_typed(ctx, &typed) == PLF_OK);
    typed.schema_major = 2;
    CHECK(api->event_publish_typed(ctx, &typed) == PLF_INCOMPATIBLE_SCHEMA);
    typed.schema_major = 1; typed.size = 2;
    CHECK(api->event_publish_typed(ctx, &typed) == PLF_INCOMPATIBLE_SCHEMA);
    int completed = 0;
    uint64_t work = 0;
    plf_status outcome = PLF_INTERNAL_ERROR;
    plf_task_state state = 999;
    CHECK(api->task_submit_ex(ctx, task_ok, &completed, &work) == PLF_OK && work);
    CHECK(api->task_wait(ctx, work, &outcome) == PLF_OK && outcome == PLF_OK);
    CHECK(api->task_get(ctx, work, &state, &outcome) == PLF_OK && state == PLF_TASK_DONE);
    CHECK(completed == 1);
    CHECK(api->task_release(ctx, work) == PLF_OK);
    CHECK(api->task_get(ctx, work, &state, &outcome) == PLF_NOT_FOUND);
    CHECK(api->task_submit_ex(ctx, task_fail, 0, &work) == PLF_OK);
    CHECK(api->task_wait(ctx, work, &outcome) == PLF_OK && outcome == PLF_TASK_FAILED);
    CHECK(api->task_get(ctx, work, &state, &outcome) == PLF_OK && state == PLF_TASK_ERROR);
    CHECK(api->task_release(ctx, work) == PLF_OK);
    CHECK(api->task_wait_idle(ctx) == PLF_OK && logs == 2);
    api->context_destroy(ctx);
    return 0;
}
