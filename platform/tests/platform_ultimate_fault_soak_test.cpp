#include "platform/ultimate/postlain_ultimate_runtime.h"
#include <cstdio>
#include <cstdlib>
#include <cstdint>
#define VERIFY(x) do{if(!(x)){std::fprintf(stderr,"FAULT SOAK FAIL %d: %s\n",__LINE__,#x);std::abort();}}while(0)
struct Worker {
    uint64_t calls=0;
    uint64_t checksum=0;
    uint64_t expected_bytes=0;
    bool fail=false;
};
static plf_status execute(void* user,uint32_t count,void* scratch,uint64_t bytes) {
    auto& work=*static_cast<Worker*>(user);
    VERIFY(scratch && bytes==work.expected_bytes);
    VERIFY(count>0);
    ++work.calls;
    for(uint32_t i=0;i<count;++i) {
        auto* data=static_cast<unsigned char*>(scratch);
        data[i%bytes]=static_cast<unsigned char>((count+i)&255U);
        work.checksum+=data[i%bytes];
    }
    return work.fail?PLF_INTERNAL_ERROR:PLF_OK;
}
int main(){
    plu_config cfg{};
    cfg.struct_size=sizeof(cfg);
    cfg.observation_max_age_ns=20000000ULL;
    cfg.recovery_cooldown_ns=2000000ULL;
    cfg.maximum_memory_bytes=4096;
    cfg.limit_units_per_epoch=512;
    plu_session* session=nullptr;
    VERIFY(plu_create(&cfg,&session)==PLF_OK);
    Worker worker{};
    constexpr uint64_t iterations=200000;
    uint64_t admitted_total=0,passed_total=0,failed_total=0,deferred=0;
    uint64_t quota_used=0;
    for(uint64_t i=1;i<=iterations;++i) {
        const uint64_t now=i*1000000ULL;
        if(i%128==1) {
            VERIFY(plu_epoch_reset(session,now)==PLF_OK);
            quota_used=0;
        }
        plu_environment env{};
        env.struct_size=sizeof(env);
        env.monotonic_ns=now;
        env.observed_mask=PLP_ACTIVE_ENV_THERMAL|PLP_ACTIVE_ENV_MEMORY|
                          PLP_ACTIVE_ENV_POWER;
        env.thermal_status=(i%17==0)?3U:0U;
        env.memory_low=(i%29==0)?1U:0U;
        env.power_save=(i%31==0)?1U:0U;
        VERIFY(plu_observe(session,&env)==PLF_OK);
        plu_work req{};
        req.struct_size=sizeof(req);
        req.kind=(i%2)?PLU_WORK_IO:PLU_WORK_CPU;
        req.importance=PLP_ACTIVE_WORK_OPTIONAL;
        req.now_ns=now+1;
        req.units=1U+static_cast<uint32_t>(i%16U);
        req.owned_memory_bytes=1U+(i%256U);
        if(i%251==0)req.deadline_ns=now;
        worker.expected_bytes=req.owned_memory_bytes;
        worker.fail=(i%97==0);
        plu_decision d{};
        d.struct_size=sizeof(d);
        const uint64_t calls_before=worker.calls;
        const auto result=plu_execute_buffered(session,&req,execute,&worker,&d);
        VERIFY(result==PLF_OK || result==PLF_INTERNAL_ERROR);
        if(d.disposition==PLU_DISPATCH_DEFER) {
            ++deferred;
            VERIFY(result==PLF_OK && d.admitted_units==0);
            VERIFY(worker.calls==calls_before);
        } else {
            VERIFY(worker.calls==calls_before+1);
            VERIFY(d.admitted_units>0 && d.admitted_units<=req.units);
            quota_used+=d.admitted_units;
            admitted_total+=d.admitted_units;
            if(result==PLF_OK)passed_total+=d.admitted_units;
            else failed_total+=d.admitted_units;
        }
        VERIFY(quota_used<=cfg.limit_units_per_epoch);
        if(i%4096==0){
            plu_snapshot snap{};snap.struct_size=sizeof(snap);
            VERIFY(plu_snapshot_state(session,&snap)==PLF_OK);
            VERIFY(snap.live_memory_bytes==0);
            VERIFY(snap.peak_memory_bytes<=cfg.maximum_memory_bytes);
            VERIFY(snap.work_completed_units==passed_total);
            VERIFY(snap.work_failed_units==failed_total);
            VERIFY(snap.deferred_count==deferred);
            VERIFY(admitted_total==passed_total+failed_total);
        }
    }
    plu_snapshot snap{};snap.struct_size=sizeof(snap);
    VERIFY(plu_snapshot_state(session,&snap)==PLF_OK);
    VERIFY(snap.work_completed_units==passed_total);
    VERIFY(snap.work_failed_units==failed_total);
    VERIFY(snap.live_memory_bytes==0 && admitted_total>0 &&
           failed_total>0 && deferred>0);
    VERIFY(plu_destroy(&session)==PLF_OK && session==nullptr);
    std::printf("Ultimate 200000-event actual-buffered failure/thermal/epoch soak PASS: %llu admitted, %llu failed, %llu deferred\n",
        static_cast<unsigned long long>(admitted_total),
        static_cast<unsigned long long>(failed_total),
        static_cast<unsigned long long>(deferred));
}
