#include "platform/ultimate/postlain_ultimate_runtime.h"
#include <stdio.h>
#include <stdlib.h>
#define VERIFY(x) do {if(!(x)){fprintf(stderr,"C ABI FAILED %d\n",__LINE__);abort();}}while(0)
static plf_status callback(void* data,uint32_t count){
    *(unsigned*)data+=count; return PLF_OK;
}
int main(void){
    plu_config cfg={0};cfg.struct_size=sizeof(cfg);
    cfg.observation_max_age_ns=500000000ULL;
    plu_session* runtime=NULL;
    VERIFY(plu_create(&cfg,&runtime)==PLF_OK);
    plu_environment observed={0};observed.struct_size=sizeof(observed);
    observed.observed_mask=PLP_ACTIVE_ENV_THERMAL|PLP_ACTIVE_ENV_MEMORY;
    observed.monotonic_ns=100ULL;
    VERIFY(plu_observe(runtime,&observed)==PLF_OK);
    plu_work req={0};req.struct_size=sizeof(req);
    req.importance=PLP_ACTIVE_WORK_OPTIONAL;req.kind=PLU_WORK_CPU;
    req.units=10;req.now_ns=101ULL;
    plu_decision dec={0};dec.struct_size=sizeof(dec);
    unsigned executed=0;
    VERIFY(plu_execute(runtime,&req,&callback,&executed,&dec)==PLF_OK);
    VERIFY(executed==10 && dec.admitted_units==10 && dec.disposition==PLU_DISPATCH_RUN);
    void* heap=NULL;
    VERIFY(plu_alloc(runtime,128,&heap)==PLF_OK && heap!=NULL);
    VERIFY(plu_free(runtime,heap)==PLF_OK);
    VERIFY(plu_free(runtime,heap)==PLF_NOT_FOUND);
    plu_snapshot snap={0};snap.struct_size=sizeof(snap);
    VERIFY(plu_snapshot_state(runtime,&snap)==PLF_OK);
    VERIFY(snap.work_completed_units==10 && snap.accepted_events==1);
    VERIFY(plu_destroy(&runtime)==PLF_OK && runtime==NULL);
    puts("Ultimate C99 ABI interoperability PASS");
    return 0;
}
