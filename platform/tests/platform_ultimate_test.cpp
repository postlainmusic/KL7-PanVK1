#include "platform/ultimate/postlain_ultimate_runtime.h"
#include <cstdio>
#include <cstdlib>
#include <cstdint>
#define CHECK(x) do { if(!(x)){std::fprintf(stderr,"FAIL %s:%d: %s\n",__FILE__,__LINE__,#x);std::abort();}}while(0)
struct CallbackData { uint64_t units=0; uint32_t calls=0; int fail=0; plu_session* session=nullptr; };
static plf_status count_work(void* data,uint32_t n) {
    auto& d=*static_cast<CallbackData*>(data);
    ++d.calls;d.units+=n;
    if(d.session){
        plu_snapshot snap{};snap.struct_size=sizeof(snap);
        CHECK(plu_snapshot_state(d.session,&snap)==PLF_INVALID_STATE); // no reentrancy
    }
    return d.fail?PLF_INTERNAL_ERROR:PLF_OK;
}
static plu_environment env_at(uint64_t now,uint32_t thermal=0,uint32_t memory=0,uint32_t saver=0){
    plu_environment e{};e.struct_size=sizeof(e);
    e.observed_mask=PLP_ACTIVE_ENV_THERMAL|PLP_ACTIVE_ENV_MEMORY|PLP_ACTIVE_ENV_POWER;
    e.monotonic_ns=now;e.thermal_status=thermal;e.memory_low=memory;e.power_save=saver;
    return e;
}
static plu_work work_at(uint64_t now,uint32_t units=100,uint32_t importance=PLP_ACTIVE_WORK_OPTIONAL){
    plu_work w{};w.struct_size=sizeof(w);w.kind=PLU_WORK_CPU;
    w.importance=importance;w.units=units;w.now_ns=now;
    return w;
}
int main(){
    plu_config cfg{};cfg.struct_size=sizeof(cfg);
    cfg.observation_max_age_ns=500000000ULL;
    cfg.recovery_cooldown_ns=200000000ULL;
    cfg.maximum_memory_bytes=8192;cfg.limit_units_per_epoch=150;
    plu_session* s=nullptr;
    CHECK(plu_create(&cfg,&s)==PLF_OK && s);
    CallbackData d{};d.session=s;
    plu_decision choice{};choice.struct_size=sizeof(choice);
    plu_work w=work_at(100);
    CHECK(plu_execute(s,&w,count_work,&d,&choice)==PLF_OK);
    CHECK(choice.disposition==PLU_DISPATCH_DEFER &&
          (choice.reason_flags&PLU_REASON_UNOBSERVED) && d.calls==0);
    auto env=env_at(101);
    CHECK(plu_observe(s,&env)==PLF_OK);
    CHECK(plu_execute(s,&w,count_work,&d,&choice)==PLF_INVALID_STATE);
    w=work_at(102,100);
    CHECK(plu_execute(s,&w,count_work,&d,&choice)==PLF_OK);
    CHECK(choice.disposition==PLU_DISPATCH_RUN && d.units==100 && d.calls==1);
    w=work_at(103);
    CHECK(plu_execute(s,&w,count_work,&d,&choice)==PLF_OK);
    CHECK(choice.disposition==PLU_DISPATCH_REDUCE && choice.admitted_units==50);
    CHECK(d.units==150);
    w=work_at(104);
    CHECK(plu_execute(s,&w,count_work,&d,&choice)==PLF_OK);
    CHECK(choice.disposition==PLU_DISPATCH_DEFER && (choice.reason_flags&PLU_REASON_BUDGET));
    CHECK(plu_epoch_reset(s,105)==PLF_OK);
    CHECK(plu_memory(s,4096,1)==PLF_OK);
    CHECK(plu_memory(s,4096,1)==PLF_OK);
    CHECK(plu_memory(s,1,1)==PLF_INVALID_STATE);
    CHECK(plu_memory(s,4096,0)==PLF_OK);
    w=work_at(106,10);w.owned_memory_bytes=5000;
    CHECK(plu_decide(s,&w,&choice)==PLF_OK && choice.disposition==PLU_DISPATCH_DEFER);
    CHECK(plu_memory(s,4096,0)==PLF_OK);
    void* actual=nullptr;
    CHECK(plu_alloc(s,256,&actual)==PLF_OK && actual);
    CHECK(plu_memory(s,256,0)==PLF_INVALID_STATE); /* Cannot fake freeing an actual allocation. */
    CHECK(plu_free(s,actual)==PLF_OK);
    CHECK(plu_free(s,actual)==PLF_NOT_FOUND);
    actual=nullptr;
    CHECK(plu_alloc(s,512,&actual)==PLF_OK);
    CHECK(plu_destroy(&s)==PLF_INVALID_STATE); /* Never leak caller-owned allocations on destroy. */
    CHECK(plu_free(s,actual)==PLF_OK);
    w.owned_memory_bytes=5000;
    CHECK(plu_decide(s,&w,&choice)==PLF_OK && choice.disposition==PLU_DISPATCH_RUN);
    d.fail=1;
    CHECK(plu_execute(s,&w,count_work,&d,&choice)==PLF_INTERNAL_ERROR);
    d.fail=0;w.owned_memory_bytes=0;
    CHECK(plu_event(s,PLU_EVENT_BACKGROUND,107)==PLF_OK);
    w=work_at(108);
    CHECK(plu_execute(s,&w,count_work,&d,&choice)==PLF_OK && 
          choice.disposition==PLU_DISPATCH_DEFER &&
          (choice.reason_flags&PLU_REASON_BACKGROUND));
    CHECK(plu_event(s,PLU_EVENT_FOREGROUND,109)==PLF_OK);
    env=env_at(110,3);
    CHECK(plu_observe(s,&env)==PLF_OK);
    w=work_at(111);
    CHECK(plu_execute(s,&w,count_work,&d,&choice)==PLF_OK &&
          choice.disposition==PLU_DISPATCH_DEFER &&
          (choice.reason_flags&PLU_REASON_THERMAL));
    // Cooling alone does not clear a 200,000,000ns hysteresis until 200000110.
    env=env_at(120,0);CHECK(plu_observe(s,&env)==PLF_OK);
    w=work_at(121);
    CHECK(plu_decide(s,&w,&choice)==PLF_OK &&
          choice.disposition==PLU_DISPATCH_DEFER &&
          (choice.reason_flags&PLU_REASON_COOLDOWN));
    env=env_at(200000111ULL,0);CHECK(plu_observe(s,&env)==PLF_OK);
    CHECK(plu_epoch_reset(s,200000111ULL)==PLF_OK);
    w=work_at(200000112ULL);
    CHECK(plu_execute(s,&w,count_work,&d,&choice)==PLF_OK &&
          choice.disposition==PLU_DISPATCH_RUN);
    CHECK(plu_epoch_reset(s,200000113ULL)==PLF_OK);
    // Expiry and no re-use of an old observation.
    w=work_at(5000001000ULL);
    CHECK(plu_execute(s,&w,count_work,&d,&choice)==PLF_OK &&
          choice.disposition==PLU_DISPATCH_DEFER &&
          (choice.reason_flags&PLU_REASON_UNOBSERVED));
    env=env_at(5000001001ULL,0,1);
    CHECK(plu_observe(s,&env)==PLF_OK);
    w=work_at(5000001002ULL,100,PLP_ACTIVE_WORK_INTERACTIVE);
    CHECK(plu_decide(s,&w,&choice)==PLF_OK &&
          choice.disposition==PLU_DISPATCH_DEFER &&
          (choice.reason_flags&PLU_REASON_MEMORY));
    w.importance=PLP_ACTIVE_WORK_CRITICAL;
    CHECK(plu_decide(s,&w,&choice)==PLF_OK &&
          choice.disposition==PLU_DISPATCH_REDUCE);
    env=env_at(5000001100ULL,0);
    CHECK(plu_observe(s,&env)==PLF_OK);
    CHECK(plu_observe(s,&env)==PLF_INVALID_STATE);
    CHECK(plu_event(s,PLU_EVENT_SHUTDOWN,5000001200ULL)==PLF_OK);
    w=work_at(5000001201ULL);
    CHECK(plu_execute(s,&w,count_work,&d,&choice)==PLF_OK &&
          choice.disposition==PLU_DISPATCH_DEFER &&
          (choice.reason_flags&PLU_REASON_SHUTDOWN));
    plu_snapshot snap{};snap.struct_size=sizeof(snap);
    CHECK(plu_snapshot_state(s,&snap)==PLF_OK);
    CHECK(snap.work_completed_units>=160 && snap.work_failed_units==10);
    CHECK(snap.live_memory_bytes==0 && snap.peak_memory_bytes==8192);
    CHECK(snap.shutdown==1 && snap.rejected_events>=1);
    CHECK(plu_destroy(&s)==PLF_OK && !s);
    puts("POSTLAIN Ultimate caller-driven orchestration PASS");
    return 0;
}
