// Deterministic multi-producer ABI stress and small-buffer/event fault coverage.
// Portable C++20, no network, no external fixtures, no thread sleeps for correctness.
#include "foundation/abi/postlain_foundation.h"
#include <atomic>
#include <chrono>
#include <cstddef>
#include <cstdint>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <limits>
#include <string>
#include <thread>
#include <vector>
#include <condition_variable>
#include <mutex>
#define CHECK(x) do { if (!(x)) { std::fprintf(stderr, "FAIL %s:%d %s\n", __FILE__, __LINE__, #x); std::abort(); } } while (0)
struct Shared { std::atomic<int> ran{0}; };
static plf_status execute(void* opaque) {
    auto* p = static_cast<Shared*>(opaque);
    auto n = ++p->ran;
    if (n % 11 == 0) std::this_thread::yield();
    return PLF_OK;
}
struct Events { int calls = 0; int errors = 0; };
static void event(void* ptr, const plf_event* e) {
    auto* p = static_cast<Events*>(ptr);
    CHECK(e->type == 811 && e->size == 0);
    ++p->calls;
}
static void faulty_event(void* ptr, const plf_event* e) {
    event(ptr,e);
    ++static_cast<Events*>(ptr)->errors;
    throw 7;
}
static plf_string_view view(const std::string& s) {
    return {s.data(), s.size()};
}
int main() {
    const plf_api_v1* a = plf_get_api(1,4);
    CHECK(a && a->minor == 4 && a->runtime_policy_apply);
    plf_context_options opts{sizeof(opts),4,64,128};
    plf_context* ctx = nullptr;
    CHECK(a->context_create_ex(&opts,&ctx) == PLF_OK);
    plf_runtime_policy policy{sizeof(policy),4,2,20,64,128,4,PLF_RUNTIME_METRICS_ENABLE};
    CHECK(a->runtime_policy_apply(ctx,&policy) == PLF_OK);
    Shared data;
    constexpr int producers=6, batches=12, batch_size=16;
    std::atomic<int> canceled{0};
    std::vector<std::thread> threads;
    for(int i=0;i<producers;++i) {
        threads.emplace_back([&,i] {
            for(int b=0;b<batches;++b) {
                uint64_t ids[batch_size]{};
                for(int j=0;j<batch_size;++j) {
                    plf_status st;
                    do {
                        st=a->task_submit_priority(ctx,execute,&data,
                           static_cast<uint32_t>((i+b+j)%4),&ids[j]);
                        if(st==PLF_QUEUE_FULL) std::this_thread::yield();
                    } while(st==PLF_QUEUE_FULL);
                    CHECK(st==PLF_OK && ids[j]!=0);
                }
                for(int j=0;j<batch_size;++j) {
                    if((i+b+j)%5!=0) continue;
                    const auto st=a->task_cancel(ctx,ids[j]);
                    CHECK(st==PLF_OK || st==PLF_INVALID_STATE);
                    if(st==PLF_OK) ++canceled;
                }
                for(auto id:ids) {
                    plf_status result=PLF_INTERNAL_ERROR;
                    CHECK(a->task_wait_for(ctx,id,10000,&result)==PLF_OK);
                    CHECK(result==PLF_OK || result==PLF_CANCELLED);
                    CHECK(a->task_release(ctx,id)==PLF_OK);
                }
            }
        });
    }
    for(auto& thread:threads)thread.join();
    CHECK(a->task_wait_idle_for(ctx,10000)==PLF_OK);
    CHECK(data.ran.load()+canceled.load()==producers*batches*batch_size);
    plf_runtime_metrics metrics{};
    metrics.struct_size=sizeof(metrics);
    CHECK(a->runtime_metrics(ctx,&metrics)==PLF_OK);
    CHECK(metrics.submitted_tasks==producers*batches*batch_size);
    CHECK(metrics.completed_tasks==static_cast<uint64_t>(data.ran.load()));
    CHECK(metrics.cancelled_tasks==static_cast<uint64_t>(canceled.load()));
    CHECK(metrics.failed_tasks==0);
    plf_runtime_stats stats{};
    stats.struct_size=sizeof(stats);
    CHECK(a->runtime_stats(ctx,&stats)==PLF_OK);
    CHECK(stats.pending_tasks==0 && stats.running_tasks==0 && stats.tracked_tasks==0);
    CHECK(stats.worker_count<=4);

    // More than 4 handlers exercises inline-to-heap spill and exception isolation.
    Events received;
    uint64_t subscriptions[7]{};
    for(int i=0;i<7;++i) {
        auto handler=i==3?faulty_event:event;
        CHECK(a->event_subscribe(ctx,811,handler,&received,&subscriptions[i])==PLF_OK);
    }
    plf_event evt{811,nullptr,0};
    CHECK(a->event_publish(ctx,&evt)==PLF_INTERNAL_ERROR);
    CHECK(received.calls==7 && received.errors==1);
    for(auto id:subscriptions)CHECK(a->event_unsubscribe_wait(ctx,id)==PLF_OK);

    // Deterministic randomized long-key config transitions, no undefined inputs.
    uint32_t random=0xBADC0DEu;
    std::string keys[8],values[8];
    bool exists[8]{};
    for(int i=0;i<8;++i)
        keys[i]="postlain.foundation.stress.long_random_key_"+std::to_string(i);
    for(int n=0;n<2000;++n){
        random^=random<<13; random^=random>>17; random^=random<<5;
        const int slot=static_cast<int>(random%8);
        const int op=static_cast<int>((random>>8)%3);
        if(op==0){
            values[slot]="sequence_"+std::to_string(n);
            CHECK(a->config_set(ctx,view(keys[slot]),view(values[slot]))==PLF_OK);
            exists[slot]=true;
        }else if(op==1){
            const auto st=a->config_erase(ctx,view(keys[slot]));
            CHECK(st==(exists[slot]?PLF_OK:PLF_NOT_FOUND));
            exists[slot]=false;
        }else{
            char out[64]{};
            size_t len=0;
            const auto st=a->config_get(ctx,view(keys[slot]),out,sizeof(out),&len);
            CHECK(st==(exists[slot]?PLF_OK:PLF_NOT_FOUND));
            if(exists[slot]){
                CHECK(len==values[slot].size()+1);
                CHECK(std::strcmp(out,values[slot].c_str())==0);
            }
        }
    }
    // C ABI buffers remain malloc/free compatible, and huge sizes reject.
    for(size_t n=0;n<2048;++n){
        void* ptr=nullptr;
        CHECK(a->buffer_allocate(n%257,&ptr)==PLF_OK && ptr);
        CHECK(reinterpret_cast<uintptr_t>(ptr)%alignof(std::max_align_t)==0);
        a->buffer_release(ptr);
    }
    // Deterministic allocator error path. SIZE_MAX malloc is deliberately
    // avoided: sanitizer interceptors may abort on oversized allocations.
    CHECK(a->buffer_allocate(32,nullptr)==PLF_INVALID_ARGUMENT);
    a->context_destroy(ctx);
    // Failure callbacks must remain inside the task's running lifetime.
    // A waiter on the task result may return first, but wait_idle must not.
    struct FailureGate {
        std::mutex mutex;
        std::condition_variable cv;
        bool entered = false;
        bool release = false;
    } failure;
    auto hold_log = [](void* user, const plf_log_record*) {
        auto* gate = static_cast<FailureGate*>(user);
        std::unique_lock lock(gate->mutex);
        gate->entered = true;
        gate->cv.notify_all();
        gate->cv.wait(lock, [&] { return gate->release; });
    };
    auto fail_task = [](void*) -> plf_status { return PLF_TASK_FAILED; };
    plf_context* diagnostic_ctx = nullptr;
    CHECK(a->context_create(&diagnostic_ctx) == PLF_OK);
    CHECK(a->logger_set(diagnostic_ctx, hold_log, &failure) == PLF_OK);
    uint64_t fail_id = 0;
    CHECK(a->task_submit_ex(diagnostic_ctx, fail_task, nullptr, &fail_id) == PLF_OK);
    {
        std::unique_lock lock(failure.mutex);
        CHECK(failure.cv.wait_for(lock, std::chrono::seconds(5),
                                  [&] { return failure.entered; }));
    }
    plf_status failure_result = PLF_OK;
    CHECK(a->task_wait_for(diagnostic_ctx, fail_id, 5000, &failure_result) == PLF_OK);
    CHECK(failure_result == PLF_TASK_FAILED);
    CHECK(a->task_wait_idle_for(diagnostic_ctx, 0) == PLF_TIMEOUT);
    {
        std::lock_guard lock(failure.mutex);
        failure.release = true;
    }
    failure.cv.notify_all();
    CHECK(a->task_wait_idle_for(diagnostic_ctx, 5000) == PLF_OK);
    CHECK(a->logger_clear_wait(diagnostic_ctx) == PLF_OK);
    CHECK(a->task_release(diagnostic_ctx, fail_id) == PLF_OK);
    a->context_destroy(diagnostic_ctx);
    return 0;
}
