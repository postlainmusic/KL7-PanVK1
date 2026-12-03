// Standalone Linux CI differential benchmark. Build against either ABI 1.3
// static library. Never use fixed speed thresholds as acceptance criteria.
#include "foundation/abi/postlain_foundation.h"
#include <chrono>
#include <algorithm>
#include <array>
#include <cstdio>
#include <cstdlib>
#include <ctime>
#include <fstream>
#include <string>
#include <thread>
using Clock = std::chrono::steady_clock;
static plf_status noop(void*) { return PLF_OK; }
static void event_noop(void*, const plf_event*) {}
static plf_string_view key_view(const std::string& s) { return {s.data(), s.size()}; }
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
    // Repeated warmed samples expose runner jitter. Context and worker
    // remain warm; each sample executes the same 4096 tasks.
    std::array<double, 9> warm_samples{};
    for (size_t sample = 0; sample < warm_samples.size(); ++sample) {
        const auto started = Clock::now();
        for (int batch = 0; batch < 64; ++batch) {
            uint64_t ids[64]{};
            for (auto& id : ids)
                if (api->task_submit_ex(task_ctx, noop, nullptr, &id) != PLF_OK) return 21;
            plf_status done = PLF_INTERNAL_ERROR;
            if (api->task_wait(task_ctx, ids[63], &done) != PLF_OK || done != PLF_OK) return 22;
            for (auto id : ids)
                if (api->task_release(task_ctx, id) != PLF_OK) return 23;
        }
        warm_samples[sample] = millis(started);
    }
    std::sort(warm_samples.begin(), warm_samples.end());
    std::printf("BENCH_WARM samples=%zu tasks_per_sample=4096 median_ms=%.3f min_ms=%.3f max_ms=%.3f\n",
                warm_samples.size(), warm_samples[warm_samples.size()/2],
                warm_samples.front(), warm_samples.back());
    api->context_destroy(task_ctx);
    // Measure repeated lookups with keys that exceed short-string capacity.
    plf_context* lookup_ctx = nullptr;
    if (api->context_create(&lookup_ctx) != PLF_OK) return 10;
    const std::string key = "postlain.perf.foundation.long_registry_key_123456789";
    const std::string val = "enabled";
    if (api->config_set(lookup_ctx, key_view(key), key_view(val)) != PLF_OK) return 11;
    int service = 7;
    if (api->service_register(lookup_ctx, key_view(key), &service) != PLF_OK) return 12;
    uint64_t subscription = 0;
    if (api->event_subscribe(lookup_ctx, 999, event_noop, nullptr, &subscription) != PLF_OK) return 13;
    char out[16]{};
    size_t required{};
    void* found = nullptr;
    const auto lookup_start = Clock::now();
    for (int i = 0; i < 50000; ++i) {
        if (api->config_get(lookup_ctx, key_view(key), out, sizeof(out), &required) != PLF_OK)
            return 14;
        if (api->service_lookup(lookup_ctx, key_view(key), &found) != PLF_OK ||
            found != &service) return 15;
    }
    const auto lookup_ms = millis(lookup_start);
    plf_event evt{999, nullptr, 0};
    const auto event_start = Clock::now();
    for (int i = 0; i < 10000; ++i)
        if (api->event_publish(lookup_ctx, &evt) != PLF_OK) return 16;
    const auto event_ms = millis(event_start);
    api->context_destroy(lookup_ctx);
    const auto* arena_api = plf_get_api(1,6);
    if (arena_api && arena_api->arena_create) {
        constexpr int rounds = 4096;
        constexpr int per_round = 64;
        volatile unsigned char sink = 0;
        const auto ordinary_start = Clock::now();
        for(int i=0;i<rounds*per_round;++i) {
            void* bytes=nullptr;
            if (api->buffer_allocate(80,&bytes)!=PLF_OK) return 17;
            sink = *static_cast<volatile unsigned char*>(bytes) = static_cast<unsigned char>(i);
            api->buffer_release(bytes);
        }
        const auto ordinary_ms = millis(ordinary_start);
        plf_arena* scratch=nullptr;
        if(arena_api->arena_create(8192,&scratch)!=PLF_OK) return 18;
        const auto arena_start=Clock::now();
        for(int round=0;round<rounds;++round){
            for(int j=0;j<per_round;++j){
                void* bytes=nullptr;
                if(arena_api->arena_allocate(scratch,80,16,&bytes)!=PLF_OK) return 19;
                sink = *static_cast<volatile unsigned char*>(bytes) =
                    static_cast<unsigned char>(round+j);
            }
            if(arena_api->arena_reset(scratch)!=PLF_OK) return 20;
        }
        const auto scratch_ms=millis(arena_start);
        arena_api->arena_destroy(scratch);
        std::printf("BENCH_ARENA allocations=262144 malloc_free_ms=%.3f arena_ms=%.3f sink=%u\n",
                    ordinary_ms,scratch_ms,static_cast<unsigned>(sink));
    }
    std::printf("BENCH_LOOKUP pairs=50000 lookup_ms=%.3f events=10000 event_ms=%.3f\n",
        lookup_ms, event_ms);
    std::printf("BENCH cold_contexts=1200 cold_ms=%.3f noop_tasks=16384 tasks_ms=%.3f idle_threads=%ld idle_after_1200ms=%ld idle_cpu_ms=%.3f rss_kb=%ld peak_rss_kb=%ld\n",
        cold_ms, throughput_ms, idle_threads, idle_threads_after, idle_cpu_ms, rss_kb, peak_kb);
    return 0;
}
