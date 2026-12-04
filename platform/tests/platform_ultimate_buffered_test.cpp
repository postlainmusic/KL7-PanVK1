#include "platform/ultimate/postlain_ultimate_runtime.h"
#include <cassert>
#include <cstdio>
#include <cstdlib>
#include <cstdint>
#if defined(NDEBUG)
#undef NDEBUG
#endif
#define REQUIRE(x) do{if(!(x)){std::fprintf(stderr,"FAIL %d %s\n",__LINE__,#x);std::abort();}}while(0)
struct State {plu_session* session; uint32_t calls=0; uint64_t checksum=0; bool fail=false; bool raises=false;};
static plf_status buffered(void* ctx,uint32_t units,void* scratch,uint64_t bytes) {
    auto& s=*static_cast<State*>(ctx);
    ++s.calls;
    REQUIRE(scratch && bytes==256 && units>0);
    for(uint32_t i=0;i<units;++i){
        static_cast<unsigned char*>(scratch)[i%bytes]=static_cast<unsigned char>(i^0xa5);
        s.checksum+=static_cast<unsigned char*>(scratch)[i%bytes];
    }
    void* impossible=nullptr;
    REQUIRE(plu_alloc(s.session,12,&impossible)==PLF_INVALID_STATE);
    REQUIRE(!impossible);
    if(s.raises)throw 17;
    return s.fail?PLF_INTERNAL_ERROR:PLF_OK;
}
int main(){
    plu_config cfg{};cfg.struct_size=sizeof(cfg);cfg.observation_max_age_ns=500000000ULL;
    cfg.maximum_memory_bytes=512;cfg.limit_units_per_epoch=160;
    plu_session* session=nullptr;
    REQUIRE(plu_create(&cfg,&session)==PLF_OK);
    plu_execution_metrics metrics{};metrics.struct_size=sizeof(metrics);
    REQUIRE(plu_last_execution(session,&metrics)==PLF_NOT_FOUND);
    plu_environment env{};env.struct_size=sizeof(env);
    env.observed_mask=PLP_ACTIVE_ENV_THERMAL|PLP_ACTIVE_ENV_MEMORY;
    env.monotonic_ns=100;REQUIRE(plu_observe(session,&env)==PLF_OK);
    plu_work req{};req.struct_size=sizeof(req);req.kind=PLU_WORK_CPU;
    req.importance=PLP_ACTIVE_WORK_OPTIONAL;req.units=32;req.now_ns=101;
    req.owned_memory_bytes=256;
    State state{session};
    plu_decision d{};d.struct_size=sizeof(d);
    REQUIRE(plu_execute_buffered(session,&req,buffered,&state,&d)==PLF_OK);
    REQUIRE(d.disposition==PLU_DISPATCH_RUN && d.quota_permille==1000);
    REQUIRE(state.calls==1 && state.checksum>0);
    REQUIRE(plu_last_execution(session,&metrics)==PLF_OK);
    REQUIRE(metrics.valid_mask&PLU_METRIC_WALL);
    REQUIRE(metrics.completed_units==32 && metrics.callback_status==static_cast<uint32_t>(PLF_OK));
    REQUIRE(metrics.callback_wall_ns>0 && metrics.work_kind==PLU_WORK_CPU);
    plu_snapshot snap{};snap.struct_size=sizeof(snap);
    REQUIRE(plu_snapshot_state(session,&snap)==PLF_OK);
    REQUIRE(snap.live_memory_bytes==0 && snap.peak_memory_bytes==256);
    void* tiny=nullptr;
    REQUIRE(plu_alloc(session,1,&tiny)==PLF_OK && tiny);
    *static_cast<unsigned char*>(tiny)=0x5a;
    REQUIRE(plu_free(session,tiny)==PLF_OK);
    REQUIRE(plu_free(session,tiny)==PLF_NOT_FOUND);
    state.fail=true;req.now_ns=102;
    REQUIRE(plu_execute_buffered(session,&req,buffered,&state,&d)==PLF_INTERNAL_ERROR);
    REQUIRE(plu_last_execution(session,&metrics)==PLF_OK);
    REQUIRE(metrics.callback_status==static_cast<uint32_t>(PLF_INTERNAL_ERROR));
    REQUIRE(metrics.completed_units==0);
    REQUIRE(plu_snapshot_state(session,&snap)==PLF_OK && snap.live_memory_bytes==0);
    state.fail=false;state.raises=true;req.now_ns=103;
    REQUIRE(plu_execute_buffered(session,&req,buffered,&state,&d)==PLF_INTERNAL_ERROR);
    REQUIRE(plu_snapshot_state(session,&snap)==PLF_OK && snap.live_memory_bytes==0);
    state.raises=false;req.now_ns=104;req.owned_memory_bytes=513;
    REQUIRE(plu_execute_buffered(session,&req,buffered,&state,&d)==PLF_OK);
    REQUIRE(d.disposition==PLU_DISPATCH_DEFER && (d.reason_flags&PLU_REASON_BUDGET));
    REQUIRE(state.calls==3);
    REQUIRE(plu_last_execution(session,&metrics)==PLF_OK &&
            metrics.disposition==PLU_DISPATCH_DEFER && metrics.valid_mask==0);
    req.owned_memory_bytes=256;req.now_ns=105;req.units=90;
    REQUIRE(plu_execute_buffered(session,&req,buffered,&state,&d)==PLF_OK);
    /* Failed callbacks also consume epoch opportunity: 32 + 32 + 32
     * admitted units leave exactly 64 of the 160-unit epoch. */
    REQUIRE(d.disposition==PLU_DISPATCH_REDUCE && d.admitted_units==64);
    REQUIRE(d.quota_permille==711);
    REQUIRE(plu_snapshot_state(session,&snap)==PLF_OK);
    REQUIRE(snap.live_memory_bytes==0 && snap.work_completed_units==96);
    req.now_ns=106;
    REQUIRE(plu_execute_buffered(session,&req,buffered,&state,&d)==PLF_OK);
    REQUIRE(d.disposition==PLU_DISPATCH_DEFER && d.admitted_units==0);
    REQUIRE(plu_destroy(&session)==PLF_OK && session==nullptr);
    std::puts("Ultimate buffered callback, execution profiling and budget recovery PASS");
}
