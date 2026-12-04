#include "foundation/abi/postlain_foundation.h"
#include "sdk/cpp/postlain_foundation.hpp"
#include <condition_variable>
#include <chrono>
#include <thread>
#include <cstddef>
#include <cstdint>
#include <cstdio>
#include <cstdlib>
#include <mutex>
#include <vector>
#define CHECK(x) do { if (!(x)) { std::fprintf(stderr, "FAIL %s:%d: %s\n", __FILE__, __LINE__, #x); std::abort(); } } while (0)
struct Gate {
    std::mutex mutex;
    std::condition_variable cv;
    uint32_t entered = 0;
    bool released = false;
};
static plf_status hold(void* opaque) {
    auto* gate = static_cast<Gate*>(opaque);
    std::unique_lock lock(gate->mutex);
    ++gate->entered;
    gate->cv.notify_all();
    gate->cv.wait(lock, [&] { return gate->released; });
    return PLF_OK;
}
struct OrderedTask { std::vector<int>* order; int value; };
static plf_status ordered(void* p) {
    auto* t = static_cast<OrderedTask*>(p);
    t->order->push_back(t->value);
    return PLF_OK;
}
static void throw_event(void*, const plf_event*) { throw 17; }
static void increment_event(void* p, const plf_event*) { ++*static_cast<int*>(p); }
int main() {
    auto* api = plf_get_api(1, 3);
    CHECK(api && api->minor == 3 &&
          api->struct_size == offsetof(plf_api_v1, runtime_policy_apply));
    CHECK(api->runtime_policy_apply == nullptr);
    CHECK(plf_get_api(1, 4)->struct_size == offsetof(plf_api_v1, runtime_lifecycle));
    CHECK(plf_get_api(1, 5)->struct_size == offsetof(plf_api_v1, arena_create));
    CHECK(plf_get_api(1, 6)->struct_size == sizeof(plf_api_v1));
    CHECK(plf_get_api(1, 7) == nullptr);
    CHECK(plf_get_api(1, 2)->struct_size == offsetof(plf_api_v1, context_create_ex));
    CHECK(plf_get_api(1, 2)->context_create_ex == nullptr);
    plf_context* invalid = reinterpret_cast<plf_context*>(uintptr_t{1});
    CHECK(api->context_create_ex(nullptr, &invalid) == PLF_INVALID_ARGUMENT && invalid == nullptr);
    plf_context_options opts{sizeof(plf_context_options), 4, 32, 64};
    opts.worker_count = PLF_MAX_WORKERS + 1;
    CHECK(api->context_create_ex(&opts, &invalid) == PLF_INVALID_ARGUMENT);
    opts.worker_count = 4;
    plf_context* parallel = nullptr;
    CHECK(api->context_create_ex(&opts, &parallel) == PLF_OK && parallel);
    // Idle context consumes zero workers and no worker is scheduled before submission.
    plf_runtime_stats idle_stats{};
    idle_stats.struct_size = sizeof(idle_stats);
    CHECK(api->runtime_stats(parallel, &idle_stats) == PLF_OK);
    CHECK(idle_stats.worker_count == 0 && idle_stats.pending_tasks == 0);
    Gate gate;
    uint64_t ids[4]{};
    for (auto& id : ids) CHECK(api->task_submit_ex(parallel, hold, &gate, &id) == PLF_OK);
    {
        std::unique_lock lock(gate.mutex);
        gate.cv.wait(lock, [&] { return gate.entered == 4; });
    }
    plf_runtime_stats stats{};
    stats.struct_size = sizeof(stats);
    CHECK(api->runtime_stats(parallel, &stats) == PLF_OK);
    CHECK(stats.worker_count == 4 && stats.running_tasks == 4 &&
          stats.pending_tasks == 0 && stats.tracked_tasks == 4);
    plf_status result = PLF_INTERNAL_ERROR;
    CHECK(api->task_wait_for(parallel, ids[0], 1, &result) == PLF_TIMEOUT);
    CHECK(api->task_wait_idle_for(parallel, 1) == PLF_TIMEOUT);
    {
        std::lock_guard lock(gate.mutex);
        gate.released = true;
    }
    gate.cv.notify_all();
    for (auto id : ids) {
        CHECK(api->task_wait_for(parallel, id, 10000, &result) == PLF_OK && result == PLF_OK);
        CHECK(api->task_release(parallel, id) == PLF_OK);
    }
    CHECK(api->task_wait_idle_for(parallel, 10000) == PLF_OK);
    CHECK(api->runtime_stats(parallel, &stats) == PLF_OK);
    CHECK(stats.running_tasks == 0 && stats.pending_tasks == 0 && stats.tracked_tasks == 0);
    // Retire the pool after an idle grace period. No background spin.
    bool retired = false;
    for (int i = 0; i < 300; ++i) {
        CHECK(api->runtime_stats(parallel, &stats) == PLF_OK);
        if (stats.worker_count == 0) { retired = true; break; }
        std::this_thread::sleep_for(std::chrono::milliseconds(10));
    }
    CHECK(retired);
    // A retired pool must restart workers on a new burst.
    uint64_t after_idle = 0;
    int after_idle_counter = 0;
    CHECK(api->task_submit_ex(parallel, [](void* p) -> plf_status {
        ++*static_cast<int*>(p);
        return PLF_OK;
    }, &after_idle_counter, &after_idle) == PLF_OK);
    CHECK(api->task_wait_for(parallel, after_idle, 10000, &result) == PLF_OK);
    CHECK(api->task_release(parallel, after_idle) == PLF_OK);
    CHECK(after_idle_counter == 1);
    int received = 0;
    uint64_t throw_id = 0, count_id = 0;
    CHECK(api->event_subscribe(parallel, 800, throw_event, nullptr, &throw_id) == PLF_OK);
    CHECK(api->event_subscribe(parallel, 800, increment_event, &received, &count_id) == PLF_OK);
    plf_event event{800, nullptr, 0};
    CHECK(api->event_publish(parallel, &event) == PLF_INTERNAL_ERROR);
    CHECK(received == 1);
    CHECK(api->event_unsubscribe_wait(parallel, throw_id) == PLF_OK);
    CHECK(api->event_unsubscribe_wait(parallel, count_id) == PLF_OK);
    api->context_destroy(parallel);
    plf_context* serial = nullptr;
    CHECK(api->context_create(&serial) == PLF_OK);
    stats.struct_size = sizeof(stats);
    CHECK(api->runtime_stats(serial, &stats) == PLF_OK && stats.worker_count == 0);
    Gate blocking;
    uint64_t block_id{};
    CHECK(api->task_submit_ex(serial, hold, &blocking, &block_id) == PLF_OK);
    CHECK(api->runtime_stats(serial, &stats) == PLF_OK && stats.worker_count == 1);
    {
        std::unique_lock lock(blocking.mutex);
        blocking.cv.wait(lock, [&] { return blocking.entered == 1; });
    }
    std::vector<int> order;
    OrderedTask queued[]{{&order, 0}, {&order, 3}, {&order, 1}, {&order, 4}};
    uint64_t qids[4]{};
    CHECK(api->task_submit_priority(serial, ordered, &queued[0], 0, &qids[0]) == PLF_OK);
    CHECK(api->task_submit_priority(serial, ordered, &queued[1], 3, &qids[1]) == PLF_OK);
    CHECK(api->task_submit_priority(serial, ordered, &queued[2], 1, &qids[2]) == PLF_OK);
    CHECK(api->task_submit_priority(serial, ordered, &queued[3], 3, &qids[3]) == PLF_OK);
    CHECK(api->task_submit_priority(serial, ordered, &queued[0], 4, &qids[0]) == PLF_INVALID_ARGUMENT);
    {
        std::lock_guard lock(blocking.mutex);
        blocking.released = true;
    }
    blocking.cv.notify_all();
    CHECK(api->task_wait_idle_for(serial, 10000) == PLF_OK);
    CHECK((order == std::vector<int>{3, 4, 1, 0}));
    for (auto id : qids) CHECK(api->task_release(serial, id) == PLF_OK);
    CHECK(api->task_release(serial, block_id) == PLF_OK);
    api->context_destroy(serial);
    postlain::foundation::Context wrapped(opts);
    CHECK(wrapped.supports_minor3());
    plf_runtime_stats wrapped_stats{};
    CHECK(wrapped.statistics(wrapped_stats) == PLF_OK && wrapped_stats.worker_count == 0);
    CHECK(wrapped.wait_idle_for(0) == PLF_OK);
    CHECK(wrapped.set_f64("volume", 0.25) == PLF_OK);
    plf_config_value cfg{};
    CHECK(wrapped.get_typed("volume", cfg) == PLF_OK &&
          cfg.kind == PLF_CONFIG_F64 && cfg.data.f64 == 0.25);
    return 0;
}
