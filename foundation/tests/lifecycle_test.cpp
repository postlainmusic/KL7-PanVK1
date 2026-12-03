#include "foundation/abi/postlain_foundation.h"
#include "sdk/cpp/postlain_foundation.hpp"
#include <chrono>
#include <condition_variable>
#include <cstddef>
#include <cstdio>
#include <cstdlib>
#include <mutex>
#include <thread>
#define CHECK(x) do { if (!(x)) { std::fprintf(stderr, "FAIL %s:%d: %s\n", __FILE__, __LINE__, #x); std::abort(); } } while(0)
struct Gate {
    std::mutex mu;
    std::condition_variable cv;
    bool entered=false;
    bool done=false;
};
static plf_status blocking(void* ptr) {
    auto* g=static_cast<Gate*>(ptr);
    std::unique_lock lock(g->mu);
    g->entered=true;
    g->cv.notify_all();
    g->cv.wait(lock,[&]{return g->done;});
    return PLF_OK;
}
static plf_status noop(void*){return PLF_OK;}
int main(){
    const auto* api=plf_get_api(1,5);
    CHECK(api && api->minor==5 &&
          api->struct_size==offsetof(plf_api_v1,arena_create));
    CHECK(api->arena_create==nullptr);
    CHECK(plf_get_api(1,6)->struct_size==sizeof(plf_api_v1));
    CHECK(plf_get_api(1,4)->struct_size==offsetof(plf_api_v1,runtime_lifecycle));
    CHECK(plf_get_api(1,4)->runtime_trim==nullptr);
    plf_context_options opts{sizeof(opts),2,32,64};
    postlain::foundation::Context ctx(opts);
    CHECK(ctx.supports_minor5());
    plf_lifecycle_snapshot life{};
    CHECK(ctx.lifecycle(life)==PLF_OK);
    CHECK(life.state==PLF_LIFECYCLE_DORMANT &&
          life.live_workers==0 && life.worker_storage_allocated==0);
    CHECK(ctx.trim(0)==PLF_INVALID_ARGUMENT);
    CHECK(ctx.trim(8)==PLF_INVALID_ARGUMENT);
    CHECK(ctx.trim()==PLF_OK);
    plf_runtime_policy policy{sizeof(policy),2,2,8,32,64,0,0};
    CHECK(ctx.apply_policy(policy)==PLF_OK);
    int service=55;
    const auto* a=ctx.api();
    CHECK(a->config_set(ctx.native_handle(),{"state-key",9},{"persist",7})==PLF_OK);
    CHECK(a->service_register(ctx.native_handle(),{"borrowed",8},&service)==PLF_OK);
    Gate gate;
    uint64_t id=0;
    CHECK(ctx.submit(blocking,&gate,id)==PLF_OK);
    {
        std::unique_lock lock(gate.mu);
        CHECK(gate.cv.wait_for(lock,std::chrono::seconds(10),[&]{return gate.entered;}));
    }
    CHECK(ctx.lifecycle(life)==PLF_OK && life.state==PLF_LIFECYCLE_ACTIVE);
    CHECK(ctx.trim()==PLF_INVALID_STATE);
    {
        std::lock_guard lock(gate.mu);
        gate.done=true;
    }
    gate.cv.notify_all();
    plf_status result=PLF_INVALID_STATE;
    CHECK(ctx.wait_for(id,10000,result)==PLF_OK && result==PLF_OK);
    // Completed tracked results must remain valid across trimming.
    CHECK(ctx.wait_idle_for(10000)==PLF_OK);
    bool retired=false;
    for(int i=0;i<300;++i){
        CHECK(ctx.lifecycle(life)==PLF_OK);
        if(life.state==PLF_LIFECYCLE_QUIESCENT){retired=true;break;}
        std::this_thread::sleep_for(std::chrono::milliseconds(5));
    }
    CHECK(retired && life.worker_storage_allocated==1 && life.live_workers==0);
    CHECK(ctx.trim()==PLF_OK);
    CHECK(ctx.lifecycle(life)==PLF_OK &&
          life.state==PLF_LIFECYCLE_DORMANT && life.worker_storage_allocated==0);
    plf_task_state state=PLF_TASK_PENDING;
    CHECK(a->task_get(ctx.native_handle(),id,&state,&result)==PLF_OK &&
          state==PLF_TASK_DONE && result==PLF_OK);
    CHECK(ctx.release(id)==PLF_OK);
    char value[16]{};
    size_t required=0;
    CHECK(a->config_get(ctx.native_handle(),{"state-key",9},value,sizeof(value),&required)==PLF_OK);
    CHECK(required==8 && value[0]=='p');
    void* ptr=nullptr;
    CHECK(a->service_lookup(ctx.native_handle(),{"borrowed",8},&ptr)==PLF_OK && ptr==&service);
    for(int i=0;i<30;++i){
        uint64_t work=0;
        CHECK(ctx.submit(noop,nullptr,work)==PLF_OK);
        CHECK(ctx.wait_for(work,10000,result)==PLF_OK && result==PLF_OK);
        CHECK(ctx.release(work)==PLF_OK);
        bool idle=false;
        for(int retry=0;retry<300;++retry){
            CHECK(ctx.lifecycle(life)==PLF_OK);
            if(life.state==PLF_LIFECYCLE_QUIESCENT){idle=true;break;}
            std::this_thread::sleep_for(std::chrono::milliseconds(2));
        }
        CHECK(idle);
        CHECK(ctx.trim()==PLF_OK);
        CHECK(ctx.lifecycle(life)==PLF_OK &&
              life.state==PLF_LIFECYCLE_DORMANT && life.worker_storage_allocated==0);
    }
    CHECK(a->service_unregister(ctx.native_handle(),{"borrowed",8})==PLF_OK);
    CHECK(a->config_erase(ctx.native_handle(),{"state-key",9})==PLF_OK);
    return 0;
}
