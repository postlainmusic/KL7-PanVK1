// Standalone Linux CI differential benchmark. Build against either ABI 1.3
// static library. Never use fixed speed thresholds as acceptance criteria.
#include "foundation/abi/postlain_foundation.h"
#include <chrono>
#include <cstdio>
#include <cstdlib>
#include <ctime>
#include <fstream>
#include <string>
#include <thread>
using Clock = std::chrono::steady_clock;
static plf_status noop(void*) { return PLF_OK; }
static long number_in_status(const char* field) {
    std::ifstream input("/proc/self/status");
    std::string key;
    while (input >> key) {
        if (key == field) {
            long result = -1;
            input >> result;
            return result;
        }
        std::string ignored;
        std::getline(input, ignored);
    }
    return -1;
}
static double millis(Clock::time_point start) {
    return std::chrono::duration<double, std::milli>(Clock::now() - start).count();
}
int main() {
    const auto* api = plf_get_api(1, 3);
    if (!api || !api->context_create_ex) return 2;
    plf_context_options opts{sizeof(opts), 4, 256, 512};
    plf_context* ctx = nullptr;
    if (api->context_create_ex(&opts, &ctx) != PLF_OK) return 3;
    const auto idle_threads = number_in_status("Threads:");
    const auto idle_cpu_start = std::clock();
    std::this_thread::sleep_for(std::chrono::milliseconds(1200));
    const auto idle_cpu_ms = 1000.0 * (std::clock() - idle_cpu_start) / CLOCKS_PER_SEC;
    const auto idle_threads_after = number_in_status("Threads:");
    api->context_destroy(ctx);
    const auto cold_start = Clock::now();
    for (int i = 0; i < 1200; ++i) {
        plf_context* one = nullptr;
        if (api->context_create_ex(&opts, &one) != PLF_OK) return 4;
        api->context_destroy(one);
    }
    const auto cold_ms = millis(cold_start);
    const auto rss_kb = number_in_status("VmRSS:");
    const auto peak_kb = number_in_status("VmHWM:");
    plf_context* task_ctx = nullptr;
    if (api->context_create(&task_ctx) != PLF_OK) return 5;
    // Both implementations begin the hot-path test with an already-running worker.
    // Cold thread creation is intentionally measured in the separate context test.
    uint64_t warm = 0;
    plf_status warm_result = PLF_INTERNAL_ERROR;
    if (api->task_submit_ex(task_ctx, noop, nullptr, &warm) != PLF_OK ||
        api->task_wait(task_ctx, warm, &warm_result) != PLF_OK ||
        warm_result != PLF_OK || api->task_release(task_ctx, warm) != PLF_OK) return 9;
    const auto throughput_start = Clock::now();
    for (int batch = 0; batch < 256; ++batch) {
        uint64_t ids[64]{};
        for (auto& id : ids)
            if (api->task_submit_ex(task_ctx, noop, nullptr, &id) != PLF_OK) return 6;
        plf_status result = PLF_INTERNAL_ERROR;
        if (api->task_wait(task_ctx, ids[63], &result) != PLF_OK || result != PLF_OK) return 7;
        for (auto id : ids)
            if (api->task_release(task_ctx, id) != PLF_OK) return 8;
    }
    const auto throughput_ms = millis(throughput_start);
    api->context_destroy(task_ctx);
    std::printf("BENCH cold_contexts=1200 cold_ms=%.3f noop_tasks=16384 tasks_ms=%.3f idle_threads=%ld idle_after_1200ms=%ld idle_cpu_ms=%.3f rss_kb=%ld peak_rss_kb=%ld\n",
        cold_ms, throughput_ms, idle_threads, idle_threads_after, idle_cpu_ms, rss_kb, peak_kb);
    return 0;
}
