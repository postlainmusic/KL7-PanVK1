#include "foundation/abi/postlain_foundation.h"
#include "sdk/cpp/postlain_foundation.hpp"
#include <chrono>
#include <condition_variable>
#include <cstddef>
#include <cstdio>
#include <cstdlib>
#include <mutex>
#include <thread>
#include <vector>
#define CHECK(x) do { if (!(x)) { std::fprintf(stderr, "FAIL %s:%d: %s\n", __FILE__, __LINE__, #x); std::abort(); } } while (0)
struct Gate {
    std::mutex mu;
    std::condition_variable cv;
    bool started = false;
    bool released = false;
};
static plf_status hold(void* p) {
    auto* g = static_cast<Gate*>(p);
    std::unique_lock lock(g->mu);
    g->started = true;
    g->cv.notify_all();
    g->cv.wait(lock, [&]{return g->released;});
    return PLF_OK;
}
struct TaskData { std::vector<int>* order; int value; };
static plf_status ordered(void* p) {
    auto* d = static_cast<TaskData*>(p);
    d->order->push_back(d->value);
    return PLF_OK;
}
static plf_status failed(void*) { return PLF_TASK_FAILED; }
int main() {
    auto* api = plf_get_api(1, 4);
    CHECK(api && api->minor == 4 &&
          api->struct_size == offsetof(plf_api_v1, runtime_lifecycle));
    CHECK(api->runtime_lifecycle == nullptr);
    CHECK(plf_get_api(1, 5)->struct_size == offsetof(plf_api_v1, arena_create));
    CHECK(plf_get_api(1, 6)->struct_size == sizeof(plf_api_v1));
    CHECK(plf_get_api(1, 3)->runtime_policy_apply == nullptr);
    plf_context_options opts{sizeof(opts), 4, 32, 48};
    postlain::foundation::Context ctx(opts);
    CHECK(ctx.supports_minor4());
    plf_runtime_policy p{sizeof(p), 1, 25, 80, 8, 16, 2,
                         PLF_RUNTIME_METRICS_ENABLE};
    CHECK(ctx.apply_policy(p) == PLF_OK);
    p.worker_limit = 5;
    CHECK(ctx.apply_policy(p) == PLF_INVALID_ARGUMENT);
    p.worker_limit = 1;
    p.fairness_quantum = 65;
    CHECK(ctx.apply_policy(p) == PLF_INVALID_ARGUMENT);
    p.fairness_quantum = 2;
    p.flags = 2;
    CHECK(ctx.apply_policy(p) == PLF_INVALID_ARGUMENT);
    p.flags = PLF_RUNTIME_METRICS_ENABLE;
    CHECK(ctx.apply_policy(p) == PLF_OK);
    Gate gate;
    uint64_t blocking = 0;
    CHECK(ctx.submit(hold, &gate, blocking) == PLF_OK);
    {
        std::unique_lock lock(gate.mu);
        CHECK(gate.cv.wait_for(lock, std::chrono::seconds(10), [&]{return gate.started;}));
    }
    plf_runtime_stats stats{};
    CHECK(ctx.statistics(stats) == PLF_OK && stats.worker_count == 1);
    std::vector<int> order;
    TaskData data[]{{&order,1},{&order,2},{&order,3},{&order,4},{&order,5}};
    uint64_t ids[5]{};
    CHECK(ctx.submit_priority(ordered, &data[0], 3, ids[0]) == PLF_OK);
    CHECK(ctx.submit_priority(ordered, &data[1], 3, ids[1]) == PLF_OK);
    CHECK(ctx.submit_priority(ordered, &data[2], 3, ids[2]) == PLF_OK);
    CHECK(ctx.submit_priority(ordered, &data[3], 3, ids[3]) == PLF_OK);
    CHECK(ctx.submit_priority(ordered, &data[4], 0, ids[4]) == PLF_OK);
    p.max_pending_tasks = 5;
    CHECK(ctx.apply_policy(p) == PLF_OK);
    uint64_t extra = 0;
    CHECK(ctx.submit(ordered, &data[0], extra) == PLF_QUEUE_FULL);
    {
        std::lock_guard lock(gate.mu);
        gate.released = true;
    }
    gate.cv.notify_all();
    CHECK(ctx.wait_idle_for(10000) == PLF_OK);
    CHECK((order == std::vector<int>{1,2,5,3,4}));
    CHECK(ctx.release(blocking) == PLF_OK);
    for (auto id : ids) CHECK(ctx.release(id) == PLF_OK);
    uint64_t failed_task = 0;
    CHECK(ctx.submit(failed, nullptr, failed_task) == PLF_OK);
    plf_status result{};
    CHECK(ctx.wait_for(failed_task, 10000, result) == PLF_OK && result == PLF_TASK_FAILED);
    CHECK(ctx.release(failed_task) == PLF_OK);
    plf_runtime_metrics m{};
    CHECK(ctx.metrics(m) == PLF_OK);
    CHECK(m.submitted_tasks == 7 && m.completed_tasks == 7 &&
          m.rejected_tasks >= 1 && m.failed_tasks == 1);
    CHECK(m.peak_pending_tasks >= 5 && m.workers_started >= 1);
    for (int cycle = 0; cycle < 20; ++cycle) {
        CHECK(ctx.wait_idle_for(10000) == PLF_OK);
        bool retired = false;
        for (int retry = 0; retry < 100; ++retry) {
            CHECK(ctx.statistics(stats) == PLF_OK);
            if (stats.worker_count == 0) { retired = true; break; }
            std::this_thread::sleep_for(std::chrono::milliseconds(5));
        }
        CHECK(retired);
        uint64_t id = 0;
        CHECK(ctx.submit(ordered, &data[0], id) == PLF_OK);
        CHECK(ctx.wait_for(id, 10000, result) == PLF_OK && result == PLF_OK);
        CHECK(ctx.release(id) == PLF_OK);
    }
    CHECK(ctx.metrics(m) == PLF_OK && m.workers_retired >= 20);
    p.worker_limit = 4;
    p.max_pending_tasks = 8;
    CHECK(ctx.apply_policy(p) == PLF_OK);
    CHECK(ctx.wait_idle_for(10000) == PLF_OK);
    return 0;
}
