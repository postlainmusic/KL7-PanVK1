#include "foundation/abi/postlain_foundation.h"
#include <atomic>
#include <condition_variable>
#include <cstdio>
#include <cstdlib>
#include <mutex>
#include <thread>
#define CHECK(x) do { if (!(x)) { std::fprintf(stderr, "check failed: %s:%d: %s\n", __FILE__, __LINE__, #x); std::abort(); } } while (0)

struct Gate {
    std::mutex mu;
    std::condition_variable cv;
    bool started = false;
    bool proceed = false;
};
static plf_status block(void* user) {
    auto* g = static_cast<Gate*>(user);
    std::unique_lock lock(g->mu);
    g->started = true;
    g->cv.notify_one();
    g->cv.wait(lock, [&] { return g->proceed; });
    return PLF_OK;
}
static plf_status never_run(void* user) {
    ++*static_cast<std::atomic<int>*>(user);
    return PLF_OK;
}
static plf_status throw_exception(void*) { throw 17; }
static void legacy_throw(void*) { throw 12; }
struct ErrorLog { std::atomic<int> calls{0}; };
static void report_error(void* ptr, const plf_log_record* record) {
    CHECK(record->level == 3);
    ++static_cast<ErrorLog*>(ptr)->calls;
}
int main() {
    auto* api = plf_get_api(1, 1);
    CHECK(api && api->struct_size == sizeof(plf_api_v1));
    plf_context* ctx = nullptr;
    CHECK(api->context_create(&ctx) == PLF_OK);
    ErrorLog log;
    CHECK(api->logger_set(ctx, report_error, &log) == PLF_OK);
    Gate gate;
    uint64_t first = 0;
    CHECK(api->task_submit_ex(ctx, block, &gate, &first) == PLF_OK);
    {
        std::unique_lock lock(gate.mu);
        gate.cv.wait(lock, [&] { return gate.started; });
    }
    std::atomic<int> calls{0};
    uint64_t second = 0;
    CHECK(api->task_submit_ex(ctx, never_run, &calls, &second) == PLF_OK);
    plf_task_state state = 999;
    plf_status result = PLF_INTERNAL_ERROR;
    CHECK(api->task_get(ctx, second, &state, &result) == PLF_OK && state == PLF_TASK_PENDING);
    CHECK(api->task_cancel(ctx, second) == PLF_OK);
    CHECK(api->task_wait(ctx, second, &result) == PLF_OK && result == PLF_CANCELLED);
    CHECK(api->task_get(ctx, second, &state, &result) == PLF_OK && state == PLF_TASK_CANCELLED);
    CHECK(api->task_release(ctx, second) == PLF_OK);
    CHECK(calls == 0);
    CHECK(api->task_cancel(ctx, first) == PLF_INVALID_STATE);
    CHECK(api->task_release(ctx, first) == PLF_INVALID_STATE);
    {
        std::lock_guard lock(gate.mu);
        gate.proceed = true;
    }
    gate.cv.notify_one();
    CHECK(api->task_wait(ctx, first, &result) == PLF_OK && result == PLF_OK);
    CHECK(api->task_release(ctx, first) == PLF_OK);
    uint64_t failing = 0;
    CHECK(api->task_submit_ex(ctx, throw_exception, nullptr, &failing) == PLF_OK);
    CHECK(api->task_wait(ctx, failing, &result) == PLF_OK && result == PLF_TASK_FAILED);
    CHECK(api->task_release(ctx, failing) == PLF_OK);
    CHECK(api->task_submit(ctx, legacy_throw, nullptr) == PLF_OK);
    CHECK(api->task_wait_idle(ctx) == PLF_OK);
    CHECK(api->config_erase(ctx, {"missing", 7}) == PLF_NOT_FOUND);
    CHECK(api->event_schema_register(ctx, 700, 1, 0, 0) == PLF_OK);
    plf_typed_event empty{700, 1, 0, nullptr, 0};
    CHECK(api->event_publish_typed(ctx, &empty) == PLF_OK);
    api->context_destroy(ctx);
    CHECK(log.calls >= 2);
    return 0;
}
