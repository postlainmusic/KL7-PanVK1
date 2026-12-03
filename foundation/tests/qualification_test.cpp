#include "foundation/abi/postlain_foundation.h"
#include <atomic>
#include <condition_variable>
#include <cstdio>
#include <cstddef>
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
    CHECK(api && api->minor == 1 &&
          api->struct_size == offsetof(plf_api_v1, config_set_typed));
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
    CHECK(plf_get_api(1, 2)->task_cancel_request(ctx, first) == PLF_INVALID_STATE);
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

    // ABI 1.2 exact negotiation and typed configuration.
    const plf_api_v1* api12 = plf_get_api(1, 2);
    CHECK(api12 && api12->minor == 2 &&
          api12->struct_size == offsetof(plf_api_v1, context_create_ex));
    CHECK(plf_get_api(1, 1)->minor == 1);
    CHECK(plf_get_api(1, 1)->struct_size == offsetof(plf_api_v1, config_set_typed));
    CHECK(plf_get_api(1, 0)->struct_size == offsetof(plf_api_v1, task_submit_ex));
    CHECK(plf_get_api(1, 3)->struct_size ==
          offsetof(plf_api_v1, runtime_policy_apply));
    CHECK(plf_get_api(1, 4)->struct_size == offsetof(plf_api_v1, runtime_lifecycle));
    CHECK(plf_get_api(1, 5)->struct_size == offsetof(plf_api_v1, arena_create));
    CHECK(plf_get_api(1, 6)->struct_size == sizeof(plf_api_v1));
    CHECK(plf_get_api(1, 7) == nullptr);
    plf_config_value setting{};
    setting.kind = PLF_CONFIG_BOOL;
    setting.data.boolean = 1;
    CHECK(api12->config_set_typed(ctx, {"enabled", 7}, &setting) == PLF_OK);
    plf_config_value actual{};
    CHECK(api12->config_get_typed(ctx, {"enabled", 7}, &actual) == PLF_OK);
    CHECK(actual.kind == PLF_CONFIG_BOOL && actual.data.boolean == 1);
    char incompatible[8];
    size_t required = 0;
    CHECK(api12->config_get(ctx, {"enabled", 7}, incompatible, sizeof incompatible, &required) == PLF_INCOMPATIBLE_TYPE);
    CHECK(api12->config_erase(ctx, {"enabled", 7}) == PLF_OK);
    setting.data.boolean = 3;
    CHECK(api12->config_set_typed(ctx, {"invalid", 7}, &setting) == PLF_INVALID_ARGUMENT);
    setting.kind = PLF_CONFIG_I64;
    setting.data.i64 = -42;
    CHECK(api12->config_set_typed(ctx, {"number", 6}, &setting) == PLF_OK);
    CHECK(api12->config_get_typed(ctx, {"number", 6}, &actual) == PLF_OK &&
          actual.kind == PLF_CONFIG_I64 && actual.data.i64 == -42);
    // Loan-based service ownership keeps borrowed instances registered while in use.
    int live_service = 71;
    void* acquired = nullptr;
    uint64_t loan = 0;
    CHECK(api12->service_register_versioned(ctx, {"clock", 5}, &live_service, 1, 3) == PLF_OK);
    CHECK(api12->service_acquire(ctx, {"clock", 5}, 2, 0, &acquired, &loan) == PLF_INCOMPATIBLE_SERVICE);
    CHECK(api12->service_acquire(ctx, {"clock", 5}, 1, 4, &acquired, &loan) == PLF_INCOMPATIBLE_SERVICE);
    CHECK(api12->service_acquire(ctx, {"clock", 5}, 1, 2, &acquired, &loan) == PLF_OK &&
          acquired == &live_service && loan != 0);
    CHECK(api12->service_unregister_versioned(ctx, {"clock", 5}) == PLF_INVALID_STATE);
    CHECK(api12->service_release(ctx, loan) == PLF_OK);
    CHECK(api12->service_release(ctx, loan) == PLF_NOT_FOUND);
    CHECK(api12->service_unregister_versioned(ctx, {"clock", 5}) == PLF_OK);
    // A cooperative callback can observe a cancellation request and terminate.
    struct Cooperative {
        std::atomic<bool> entered{false};
        std::atomic<bool> proceed{false};
        const plf_api_v1* api = nullptr;
    } cooperative;
    cooperative.api = api12;
    const auto callback = [](void* user, plf_context* current, uint64_t tid) -> plf_status {
        auto* c = static_cast<Cooperative*>(user);
        c->entered = true;
        while (!c->proceed.load()) std::this_thread::yield();
        uint32_t requested = 0;
        CHECK(c->api->task_cancel_requested(current, tid, &requested) == PLF_OK);
        return requested ? PLF_CANCELLED : PLF_OK;
    };
    uint64_t cooperative_id = 0;
    CHECK(api12->task_submit_cooperative(ctx, callback, &cooperative, &cooperative_id) == PLF_OK);
    while (!cooperative.entered.load()) std::this_thread::yield();
    CHECK(api12->task_cancel_request(ctx, cooperative_id) == PLF_OK);
    cooperative.proceed = true;
    CHECK(api12->task_wait(ctx, cooperative_id, &result) == PLF_OK && result == PLF_CANCELLED);
    CHECK(api12->task_get(ctx, cooperative_id, &state, &result) == PLF_OK &&
          state == PLF_TASK_CANCELLED);
    CHECK(api12->task_release(ctx, cooperative_id) == PLF_OK);
    CHECK(api12->task_wait_idle(ctx) == PLF_OK);
    // A normal cooperative cancellation does not produce a failure log.
    CHECK(log.calls == 2);
    // Quiescent unsubscription: no callback may outlive the wait.
    struct EventWait {
        Gate gate;
        const plf_api_v1* api = nullptr;
        plf_context* ctx = nullptr;
        uint64_t id = 0;
        std::atomic<bool> self_rejected{false};
    } event_wait;
    event_wait.api = api12;
    event_wait.ctx = ctx;
    const auto slow_event = [](void* opaque, const plf_event*) {
        auto* data = static_cast<EventWait*>(opaque);
        data->self_rejected = data->api->event_unsubscribe_wait(data->ctx, data->id) == PLF_INVALID_STATE;
        std::unique_lock lock(data->gate.mu);
        data->gate.started = true;
        data->gate.cv.notify_one();
        data->gate.cv.wait(lock, [&] { return data->gate.proceed; });
    };
    CHECK(api12->event_subscribe(ctx, 777, slow_event, &event_wait, &event_wait.id) == PLF_OK);
    plf_event sent{777, nullptr, 0};
    std::thread publisher([&] { CHECK(api12->event_publish(ctx, &sent) == PLF_OK); });
    {
        std::unique_lock lock(event_wait.gate.mu);
        event_wait.gate.cv.wait(lock, [&] { return event_wait.gate.started; });
    }
    std::atomic<bool> unsubscribe_returned{false};
    std::thread remover([&] {
        CHECK(api12->event_unsubscribe_wait(ctx, event_wait.id) == PLF_OK);
        unsubscribe_returned = true;
    });
    // Releasing the callback guarantees the waiter can finish.
    {
        std::lock_guard lock(event_wait.gate.mu);
        event_wait.gate.proceed = true;
    }
    event_wait.gate.cv.notify_all();
    publisher.join();
    remover.join();
    CHECK(event_wait.self_rejected && unsubscribe_returned);
    // Log quiescence covers the direct synchronous log_emit path.
    struct LoggerWait {
        Gate gate;
        const plf_api_v1* api;
        plf_context* ctx;
        std::atomic<bool> self_rejected{false};
    } logger_wait;
    logger_wait.api = api12;
    logger_wait.ctx = ctx;
    const auto slow_log = [](void* opaque, const plf_log_record*) {
        auto* data = static_cast<LoggerWait*>(opaque);
        data->self_rejected = data->api->logger_clear_wait(data->ctx) == PLF_INVALID_STATE;
        std::unique_lock lock(data->gate.mu);
        data->gate.started = true;
        data->gate.cv.notify_one();
        data->gate.cv.wait(lock, [&] { return data->gate.proceed; });
    };
    CHECK(api12->logger_set(ctx, slow_log, &logger_wait) == PLF_OK);
    std::thread emitter([&] {
        plf_log_record record{1, {"test", 4}, {"msg", 3}};
        CHECK(api12->log_emit(ctx, &record) == PLF_OK);
    });
    {
        std::unique_lock lock(logger_wait.gate.mu);
        logger_wait.gate.cv.wait(lock, [&] { return logger_wait.gate.started; });
    }
    std::atomic<bool> logger_returned{false};
    std::thread logger_remover([&] {
        CHECK(api12->logger_clear_wait(ctx) == PLF_OK);
        logger_returned = true;
    });
    {
        std::lock_guard lock(logger_wait.gate.mu);
        logger_wait.gate.proceed = true;
    }
    logger_wait.gate.cv.notify_all();
    emitter.join();
    logger_remover.join();
    CHECK(logger_wait.self_rejected && logger_returned);
    CHECK(api12->logger_clear_wait(ctx) == PLF_OK);
    api->context_destroy(ctx);
    CHECK(log.calls >= 2);
    return 0;
}
