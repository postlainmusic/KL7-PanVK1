#include "platform/ultimate/postlain_ultimate_runtime.h"
#include <cstdint>
#include <cstdio>
#include <cstdlib>
#define VERIFY(expr) do { if(!(expr)){std::fprintf(stderr,"ULTIMATE SOAK FAILURE at %d: %s\n", __LINE__, #expr);std::abort();} } while(0)
struct Counters {uint64_t checksum=0;uint64_t callbacks=0;};
static plf_status run(void* ctx,uint32_t units){
    auto& stats=*static_cast<Counters*>(ctx);
    ++stats.callbacks;
    for(uint32_t k=0;k<units;++k)stats.checksum=(stats.checksum*1315423911ULL)^k;
    return PLF_OK;
}
int main(){
    plu_config config{};
    config.struct_size=sizeof(config);
    config.observation_max_age_ns=20000000ULL; // 20ms
    config.recovery_cooldown_ns=3000000ULL; // 3ms
    config.limit_units_per_epoch=64;
    config.maximum_memory_bytes=4096;
    plu_session* session=nullptr;
    VERIFY(plu_create(&config,&session)==PLF_OK);
    Counters stats{};
    constexpr uint64_t total=100000;
    uint64_t admitted=0,denied=0;
    for(uint64_t i=1;i<=total;++i){
        const uint64_t tick=i*1000000ULL;
        plu_environment env{};
        env.struct_size=sizeof(env);
        env.observed_mask=PLP_ACTIVE_ENV_THERMAL|PLP_ACTIVE_ENV_MEMORY|PLP_ACTIVE_ENV_POWER;
        env.monotonic_ns=tick;
        env.thermal_status=(i%97==0)?3U:0U;
        env.memory_low=(i%311==0)?1U:0U;
        env.power_save=(i%443==0)?1U:0U;
        VERIFY(plu_observe(session,&env)==PLF_OK);
        if(i%32==1)VERIFY(plu_epoch_reset(session,tick)==PLF_OK);
        plu_work request{};
        request.struct_size=sizeof(request);
        request.kind=(i%2)?PLU_WORK_CPU:PLU_WORK_IO;
        request.importance=PLP_ACTIVE_WORK_OPTIONAL;
        request.units=8;
        request.now_ns=tick+1;
        plu_decision decision{};decision.struct_size=sizeof(decision);
        VERIFY(plu_execute(session,&request,&run,&stats,&decision)==PLF_OK);
        if(decision.disposition==PLU_DISPATCH_DEFER){
            ++denied;VERIFY(decision.admitted_units==0);
        }else{
            admitted+=decision.admitted_units;
            VERIFY(decision.admitted_units<=request.units);
        }
        if(i%512==0){
            plu_snapshot snapshot{};snapshot.struct_size=sizeof(snapshot);
            VERIFY(plu_snapshot_state(session,&snapshot)==PLF_OK);
            VERIFY(snapshot.live_memory_bytes==0 && snapshot.work_completed_units==admitted);
            VERIFY(snapshot.run_count+snapshot.reduced_count==stats.callbacks);
            VERIFY(snapshot.deferred_count==denied);
            VERIFY(snapshot.accepted_events==i);
            VERIFY(snapshot.rejected_events==0);
        }
        if(i%127==0){
            void* payload=nullptr;
            VERIFY(plu_alloc(session,1024,&payload)==PLF_OK && payload);
            static_cast<unsigned char*>(payload)[0]=static_cast<unsigned char>(i);
            static_cast<unsigned char*>(payload)[1023]=static_cast<unsigned char>(i>>8);
            VERIFY(plu_free(session,payload)==PLF_OK);
        }
    }
    plu_snapshot end{};end.struct_size=sizeof(end);
    VERIFY(plu_snapshot_state(session,&end)==PLF_OK);
    VERIFY(end.live_memory_bytes==0 && end.peak_memory_bytes==1024);
    VERIFY(end.work_completed_units==admitted);
    VERIFY(admitted>0 && denied>0);
    VERIFY(plu_destroy(&session)==PLF_OK && !session);
    std::printf("Ultimate soak %llu events, %llu work units, %llu deferred PASS\n",
        static_cast<unsigned long long>(total),
        static_cast<unsigned long long>(admitted),
        static_cast<unsigned long long>(denied));
}
