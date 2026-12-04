#include "platform/sdk/postlain_platform.hpp"
#include "platform/sdk/postlain_ultimate.hpp"
#include "platform/adapters/host/postlain_host_adapter.h"
#include <cstdio>
#include <cstdlib>
#define CHECK(x) do{if(!(x)){std::fprintf(stderr,"SDK FAIL %d\n",__LINE__);std::abort();}}while(0)
static plf_status work(void* user,uint32_t units) {
    *static_cast<uint64_t*>(user)+=units;
    return PLF_OK;
}
int main(){
    plp_adapter_v1 adapter{};adapter.struct_size=sizeof(adapter);
    CHECK(plp_host_adapter_make(&adapter)==PLF_OK);
    const auto* api=plp_get_api(1,0);
    plp_host* host=nullptr;
    CHECK(api->create(&adapter,&host)==PLF_OK);
    postlain::platform::HostView host_view(host);
    CHECK(host_view.available());
    plp_runtime_snapshot snapshot{};
    CHECK(host_view.snapshot(snapshot)==PLF_OK);
    CHECK(snapshot.platform==adapter.platform);
    plu_config cfg{};cfg.struct_size=sizeof(cfg);
    cfg.observation_max_age_ns=1000000;
    plu_session* session=nullptr;
    CHECK(plu_create(&cfg,&session)==PLF_OK);
    postlain::platform::UltimateView view(session);
    CHECK(view.available());
    plu_environment environment{};environment.struct_size=sizeof(environment);
    environment.observed_mask=PLP_ACTIVE_ENV_THERMAL|PLP_ACTIVE_ENV_MEMORY;
    environment.monotonic_ns=100;
    CHECK(view.observe(environment)==PLF_OK);
    plu_work request{};request.struct_size=sizeof(request);
    request.kind=PLU_WORK_CPU;request.importance=PLP_ACTIVE_WORK_OPTIONAL;
    request.now_ns=101;request.units=10;
    plu_decision decision{};
    CHECK(view.decide(request,decision)==PLF_OK &&
          decision.disposition==PLU_DISPATCH_RUN);
    uint64_t completed=0;
    CHECK(view.execute(request,work,&completed,decision)==PLF_OK && completed==10);
    plu_execution_metrics metrics{};
    CHECK(view.last_execution(metrics)==PLF_OK && metrics.completed_units==10);
    plu_snapshot runtime{};
    CHECK(view.snapshot(runtime)==PLF_OK && runtime.work_completed_units==10);
    CHECK(view.lifecycle(PLU_EVENT_SHUTDOWN,102)==PLF_OK);
    CHECK(plu_destroy(&session)==PLF_OK);
    CHECK(api->destroy_checked(&host,1000)==PLF_OK);
    std::puts("C++20 zero-owning Platform and Ultimate SDK integration PASS");
}
