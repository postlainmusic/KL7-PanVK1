#include "platform/adapters/host/postlain_process_isolation.h"
#include "platform/ultimate/postlain_unified_coordinator.h"
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <filesystem>
#include <string>
#include <thread>
#include <chrono>
#define CHECK(x) do{if(!(x)){std::fprintf(stderr,"ISOLATION FAIL %d %s\n",__LINE__,#x);std::abort();}}while(0)
int main(int argc,char** argv) {
    if(argc>1) {
        if(std::strcmp(argv[1],"--child-ok")==0)return 0;
        if(std::strcmp(argv[1],"--child-fail")==0)return 7;
        if(std::strcmp(argv[1],"--child-sleep")==0) {
            std::this_thread::sleep_for(std::chrono::seconds(2));return 0;
        }
        if(std::strcmp(argv[1],"--child-crash")==0)std::abort();
    }
    const std::string executable=std::filesystem::absolute(argv[0]).string();
    const char* arguments[2]={executable.c_str(),"--child-ok"};
    plp_isolated_request request{};
    request.struct_size=sizeof(request);
    request.absolute_executable_utf8=executable.c_str();
    request.argc=2;
    request.argv_utf8=arguments;
    request.timeout_ms=1000;
    plp_isolated_result observed{};
    observed.struct_size=sizeof(observed);
    CHECK(plp_host_isolated_run(&request,nullptr)==PLF_INVALID_ARGUMENT);
    const uint32_t original=request.timeout_ms;
    request.timeout_ms=0;
    CHECK(plp_host_isolated_run(&request,&observed)==PLF_INVALID_ARGUMENT);
    request.timeout_ms=original;
    arguments[1]="--child-ok";
    const auto result=plp_host_isolated_run(&request,&observed);
#if defined(__ANDROID__) || (defined(__APPLE__) && TARGET_OS_IPHONE)
    CHECK(result==PLF_NOT_FOUND);
#else
    CHECK(result==PLF_OK);
    CHECK(observed.state==PLP_ISOLATE_EXITED &&
          observed.exit_code==0 && observed.observed==1);
    arguments[1]="--child-fail";
    CHECK(plp_host_isolated_run(&request,&observed)==PLF_OK);
    CHECK(observed.state==PLP_ISOLATE_EXITED && observed.exit_code==7);
    arguments[1]="--child-crash";
    CHECK(plp_host_isolated_run(&request,&observed)==PLF_OK);
    /* Windows Error Reporting can delay an abort beyond the bounded wait.
     * That is still successfully isolated as a timed-out child, not a
     * parent crash or false successful callback. */
    CHECK(observed.state==PLP_ISOLATE_CRASHED ||
          observed.state==PLP_ISOLATE_TIMEOUT ||
          (observed.state==PLP_ISOLATE_EXITED && observed.exit_code!=0));
    arguments[1]="--child-sleep";
    request.timeout_ms=20;
    CHECK(plp_host_isolated_run(&request,&observed)==PLF_OK);
    CHECK(observed.state==PLP_ISOLATE_TIMEOUT);
    CHECK(observed.elapsed_wall_ns>0);
    arguments[1]="--child-ok";
    request.timeout_ms=1000;
    CHECK(plp_host_isolated_run(&request,&observed)==PLF_OK);
    CHECK(observed.state==PLP_ISOLATE_EXITED && observed.exit_code==0);
#endif

#if !defined(__ANDROID__) && !defined(__EMSCRIPTEN__)
    /* The exact same isolated executable callback is governed by the
     * unified runtime fault breaker, with no background auto-restart. */
    plu_coord_config cfg{};cfg.struct_size=sizeof(cfg);
    cfg.core.struct_size=sizeof(cfg.core);
    cfg.core.observation_max_age_ns=1000000ULL;
    cfg.breaker_cooldown_ns=10;
    cfg.breaker_failure_threshold=2;
    cfg.maximum_jobs_per_tick=1;
    plu_coordinator* coordinator=nullptr;
    CHECK(plu_coord_create(&cfg,&coordinator)==PLF_OK);
    plp_isolated_coord_task task{};task.struct_size=sizeof(task);
    task.request=request;task.request.timeout_ms=500;
    task.request.argv_utf8=arguments;
    plu_coord_job job{};job.struct_size=sizeof(job);
    job.id=19;job.kind=PLU_WORK_CPU;
    job.importance=PLP_ACTIVE_WORK_OPTIONAL;
    job.units=1;job.estimated_wall_ns=1000000;
    job.callback=plp_host_isolated_coord_callback;job.user=&task;
    plu_coord_result decision{};decision.struct_size=sizeof(decision);
    plu_coord_signal signal{};signal.struct_size=sizeof(signal);
    signal.os.struct_size=sizeof(signal.os);
    signal.os.observed_mask=PLP_ACTIVE_ENV_THERMAL|PLP_ACTIVE_ENV_MEMORY;
    arguments[1]="--child-crash";
    for(uint64_t tick=100;tick<102;++tick) {
        signal.now_ns=tick;signal.os.monotonic_ns=tick;
        CHECK(plu_coord_tick(coordinator,&signal,&job,1,&decision,1)==PLF_OK);
        CHECK(decision.status==static_cast<uint32_t>(PLF_INTERNAL_ERROR));
    }
    CHECK(decision.circuit_open_until_ns==111);
    signal.now_ns=102;signal.os.monotonic_ns=102;
    CHECK(plu_coord_tick(coordinator,&signal,&job,1,&decision,1)==PLF_OK);
    CHECK(decision.disposition==PLU_DISPATCH_DEFER &&
          decision.reason_flags&PLU_COORD_REASON_BREAKER);
    arguments[1]="--child-ok";
    signal.now_ns=112;signal.os.monotonic_ns=112;
    CHECK(plu_coord_tick(coordinator,&signal,&job,1,&decision,1)==PLF_OK);
    CHECK(decision.status==static_cast<uint32_t>(PLF_OK) &&
          decision.consecutive_faults==0);
    CHECK(plu_coord_destroy(&coordinator)==PLF_OK);
#endif
    std::puts("Host child-process crash, bounded timeout and restart recovery PASS");
}
