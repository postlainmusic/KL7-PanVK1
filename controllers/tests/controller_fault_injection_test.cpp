#include "controllers/master/postlain_controller.h"
#include <atomic>
#include <chrono>
#include <cstdio>
#include <cstdlib>
#include <initializer_list>
#include <stdexcept>
#include <string>
#include <thread>

#define CHECK(x) do { if (!(x)) { std::fprintf(stderr,"FAIL line %d: %s\n",__LINE__,#x); std::abort(); } } while (0)
namespace {
enum Phase { INIT, START, STOP, SHUTDOWN, SUSPEND, RESUME, COUNT };
struct Fixture {
    int calls[COUNT]{};
    int fail_phase=-1, fail_count=0;
    bool throw_failure=false, blocking_task=false, check_reentry=false, denied_reentry=false;
    std::atomic<bool> release{false};
    plc_controller* controller=nullptr;
};
plf_string_view str(const char* s) { return {s,std::char_traits<char>::length(s)}; }
void blocking(void* user) {
    auto* f=static_cast<Fixture*>(user);
    while (!f->release.load(std::memory_order_acquire))
        std::this_thread::sleep_for(std::chrono::milliseconds(1));
}
plf_status fire(Fixture* f, int phase, plf_context* core) {
    CHECK(core); ++f->calls[phase];
    if (f->fail_phase==phase && f->fail_count>0) {
        --f->fail_count;
        if (f->throw_failure) throw std::runtime_error("fault injection");
        return PLF_INTERNAL_ERROR;
    }
    if (phase==START && f->check_reentry) {
        const auto* a=plc_get_api(1,4);
        f->denied_reentry=a->stop_one(f->controller,str("unit"))==PLF_INVALID_STATE;
    }
    if (phase==START && f->blocking_task)
        return plf_get_api(PLF_ABI_MAJOR,PLF_ABI_MINOR)->task_submit(core,blocking,f);
    return PLF_OK;
}
struct BlockedCallback {
    std::atomic<bool> entered{false};
    std::atomic<bool> release{false};
};
plf_status on_blocked_start(void* user, plf_context* core) {
    CHECK(core);
    auto* f=static_cast<BlockedCallback*>(user);
    f->entered.store(true,std::memory_order_release);
    while (!f->release.load(std::memory_order_acquire))
        std::this_thread::sleep_for(std::chrono::milliseconds(1));
    return PLF_OK;
}
plf_status on_init(void* f,plf_context* c) { return fire(static_cast<Fixture*>(f),INIT,c); }
plf_status on_start(void* f,plf_context* c) { return fire(static_cast<Fixture*>(f),START,c); }
plf_status on_stop(void* f,plf_context* c) { return fire(static_cast<Fixture*>(f),STOP,c); }
plf_status on_shutdown(void* f,plf_context* c) { return fire(static_cast<Fixture*>(f),SHUTDOWN,c); }
plf_status on_suspend(void* f,plf_context* c) { return fire(static_cast<Fixture*>(f),SUSPEND,c); }
plf_status on_resume(void* f,plf_context* c) { return fire(static_cast<Fixture*>(f),RESUME,c); }
plm_module_descriptor descriptor(Fixture* f) {
    plm_module_descriptor d{};
    d.struct_size=sizeof(d); d.contract_major=PLM_CONTRACT_MAJOR;
    d.contract_minor=PLM_CONTRACT_MINOR; d.module_id=str("unit");
    d.module_version={1,0};d.initialize=on_init;d.start=on_start;
    d.stop=on_stop;d.shutdown=on_shutdown;
    d.suspend=on_suspend;d.resume=on_resume;d.user=f;
    return d;
}
plm_module_state state(plc_controller* c) {
    plm_module_state out=99;
    CHECK(plc_get_api(1,4)->get_state(c,str("unit"),&out)==PLF_OK);
    return out;
}
}
int main() {
    const auto* api=plc_get_api(1,4);
    CHECK(api && api->struct_size==sizeof(*api) && api->stop_one_for);
    CHECK(plc_get_api(1,0) && plc_get_api(1,1) && plc_get_api(1,2) && plc_get_api(1,3));
    CHECK(plc_get_api(1,5) && plc_get_api(1,6) && !plc_get_api(1,7));
    for (int phase : {INIT,START,STOP,SHUTDOWN,SUSPEND,RESUME}) {
        Fixture f{};
        plc_controller* c=nullptr;
        CHECK(api->create(0,&c)==PLF_OK && c);
        f.controller=c;auto d=descriptor(&f);
        CHECK(api->register_module(c,&d)==PLF_OK);
        if (phase==INIT || phase==START) {
            f.fail_phase=phase;f.fail_count=1;f.throw_failure=true;
            CHECK(api->activate_one(c,str("unit"))==PLF_INTERNAL_ERROR);
            CHECK(state(c)==PLM_FAILED && f.calls[SHUTDOWN]==1);
            CHECK(api->activate_one(c,str("unit"))==PLF_OK);
        } else {
            CHECK(api->activate_one(c,str("unit"))==PLF_OK);
            f.fail_phase=phase;f.fail_count=1;
            if (phase==STOP) {
                CHECK(api->stop_one_for(c,str("unit"),1000)==PLF_INTERNAL_ERROR);
                CHECK(f.calls[SHUTDOWN]==0 && state(c)==PLM_ACTIVE);
                CHECK(api->stop_one_for(c,str("unit"),1000)==PLF_OK);
                CHECK(f.calls[STOP]==2 && f.calls[SHUTDOWN]==1);
            } else if (phase==SHUTDOWN) {
                CHECK(api->stop_one_for(c,str("unit"),1000)==PLF_INTERNAL_ERROR);
                CHECK(state(c)==PLM_FAILED && f.calls[STOP]==1);
                CHECK(api->stop_all_for(c,1000)==PLF_OK);
                CHECK(f.calls[SHUTDOWN]==2 && f.calls[STOP]==1);
            } else if (phase==SUSPEND) {
                CHECK(api->suspend_one(c,str("unit"))==PLF_INTERNAL_ERROR);
                CHECK(state(c)==PLM_ACTIVE);
                CHECK(api->suspend_one(c,str("unit"))==PLF_OK);
                CHECK(state(c)==PLM_SUSPENDED);
                CHECK(api->resume_one(c,str("unit"))==PLF_OK);
            } else {
                CHECK(api->suspend_one(c,str("unit"))==PLF_OK);
                CHECK(api->resume_one(c,str("unit"))==PLF_INTERNAL_ERROR);
                CHECK(state(c)==PLM_SUSPENDED);
                CHECK(api->resume_one(c,str("unit"))==PLF_OK);
            }
        }
        CHECK(api->destroy_checked(&c,5000)==PLF_OK && c==nullptr);
    }
    {
        Fixture f{}; f.check_reentry=true;
        plc_controller* c=nullptr;
        CHECK(api->create(0,&c)==PLF_OK);f.controller=c;
        auto d=descriptor(&f);
        CHECK(api->register_module(c,&d)==PLF_OK);
        CHECK(api->activate_one(c,str("unit"))==PLF_OK && f.denied_reentry);
        CHECK(api->destroy_checked(&c,5000)==PLF_OK);
    }
    {
        Fixture f{}; f.blocking_task=true;
        plc_controller* c=nullptr;
        CHECK(api->create(0,&c)==PLF_OK);
        auto d=descriptor(&f);
        CHECK(api->register_module(c,&d)==PLF_OK);
        CHECK(api->activate_one(c,str("unit"))==PLF_OK);
        CHECK(api->stop_one_for(c,str("unit"),0)==PLF_TIMEOUT);
        CHECK(state(c)==PLM_ACTIVE && f.calls[STOP]==0);
        f.release.store(true,std::memory_order_release);
        CHECK(api->stop_one_for(c,str("unit"),5000)==PLF_OK);
        CHECK(f.calls[STOP]==1 && f.calls[SHUTDOWN]==1);
        CHECK(api->destroy_checked(&c,5000)==PLF_OK);
    }
    // Concurrent C entrypoints reject immediately while a callback owns the
    // nonblocking operation admission gate; registered_count is atomic.
    {
        BlockedCallback blocked{};
        Fixture fixture{};
        plc_controller* c=nullptr;
        CHECK(api->create(0,&c)==PLF_OK);
        auto d=descriptor(&fixture);
        d.user=&blocked;
        d.initialize=nullptr;d.start=on_blocked_start;d.stop=nullptr;
        d.shutdown=nullptr;d.suspend=nullptr;d.resume=nullptr;
        CHECK(api->register_module(c,&d)==PLF_OK);
        std::atomic<plf_status> activation{PLF_INVALID_STATE};
        std::thread t([&] { activation.store(api->activate_one(c,str("unit")),
                                           std::memory_order_release); });
        for (int n=0; n<5000 && !blocked.entered.load(std::memory_order_acquire); ++n)
            std::this_thread::sleep_for(std::chrono::milliseconds(1));
        CHECK(blocked.entered.load(std::memory_order_acquire));
        plc_controller_snapshot snap{};snap.struct_size=sizeof(snap);
        plm_module_state status=99;
        CHECK(api->snapshot(c,&snap)==PLF_INVALID_STATE);
        CHECK(api->get_state(c,str("unit"),&status)==PLF_INVALID_STATE);
        CHECK(api->registered_count(c)==1);
        CHECK(api->stop_one(c,str("unit"))==PLF_INVALID_STATE);
        CHECK(api->stop_one_for(c,str("unit"),0)==PLF_INVALID_STATE);
        blocked.release.store(true,std::memory_order_release);
        t.join();
        CHECK(activation.load(std::memory_order_acquire)==PLF_OK);
        CHECK(api->stop_one_for(c,str("unit"),1000)==PLF_OK);
        CHECK(api->destroy_checked(&c,5000)==PLF_OK && c==nullptr);
    }
    std::puts("fault injection and timed selective lifecycle verified");
}
