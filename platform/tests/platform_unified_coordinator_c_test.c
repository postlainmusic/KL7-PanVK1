#include "platform/ultimate/postlain_unified_coordinator.h"
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#define CHECK(x) do {if(!(x)){fprintf(stderr,"COORD C99 FAIL %d\n",__LINE__);abort();}}while(0)
static plf_status task(void* ctx,uint32_t units,void* scratch,uint64_t scratch_bytes) {
    uint64_t* counter=(uint64_t*)ctx;
    CHECK(scratch_bytes==16 && scratch!=NULL);
    ((unsigned char*)scratch)[0]=0xa5;
    *counter+=units;
    return PLF_OK;
}
int main(void) {
    plu_coord_config config={0};
    config.struct_size=sizeof(config);
    config.core.struct_size=sizeof(config.core);
    config.core.observation_max_age_ns=1000000;
    config.core.maximum_memory_bytes=64;
    config.breaker_failure_threshold=2;
    config.breaker_cooldown_ns=10;
    config.maximum_jobs_per_tick=1;
    plu_coordinator* c=NULL;
    CHECK(plu_coord_create(&config,&c)==PLF_OK && c!=NULL);
    uint64_t total=0;
    plu_coord_job job={0};job.struct_size=sizeof(job);
    job.id=42;job.kind=PLU_WORK_CPU;job.importance=PLP_ACTIVE_WORK_INTERACTIVE;
    job.units=8;job.scratch_bytes=16;job.estimated_wall_ns=20000;
    job.callback=task;job.user=&total;
    plu_coord_signal signal={0};signal.struct_size=sizeof(signal);
    signal.os.struct_size=sizeof(signal.os);
    signal.os.observed_mask=PLP_ACTIVE_ENV_THERMAL|PLP_ACTIVE_ENV_MEMORY;
    signal.now_ns=100;signal.os.monotonic_ns=100;
    plu_coord_result result={0};result.struct_size=sizeof(result);
    CHECK(plu_coord_tick(c,&signal,&job,1,&result,1)==PLF_OK);
    CHECK(result.disposition==PLU_DISPATCH_RUN &&
          result.authorized_units==8 && total==8);
    plu_coord_snapshot snapshot={0};snapshot.struct_size=sizeof(snapshot);
    CHECK(plu_coord_snapshot_state(c,&snapshot)==PLF_OK);
    CHECK(snapshot.succeeded_jobs==1 && snapshot.owner_live_memory_bytes==0);
    CHECK(plu_coord_destroy(&c)==PLF_OK && c==NULL);
    puts("Unified Coordinator C99 ABI and owned callback integration PASS");
}
