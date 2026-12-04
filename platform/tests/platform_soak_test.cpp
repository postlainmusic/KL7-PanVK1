#include "platform/abi/postlain_platform.h"
#if defined(NDEBUG)
#undef NDEBUG
#endif
#include <cassert>
#include <cstdio>
int main() {
    const auto* api = plp_get_api(1,0);
    plp_adapter_v1 adapter{};
    adapter.struct_size=sizeof(adapter);
    adapter.major=1; adapter.platform=PLP_PLATFORM_LINUX;
    plp_host* host=nullptr;
    assert(api->create(&adapter,&host)==PLF_OK);
    plp_resource_signal s{};
    s.struct_size=sizeof(s);
    s.foreground=1; s.latency_sensitive=1;
    s.max_workers=2; s.max_pending=8;
    s.feedback_alpha=250; s.enable_below=200; s.disable_above=900;
    s.policy.struct_size=sizeof(s.policy);
    s.policy.safety_allowed=1; s.policy.default_enabled=1;
    plc_controller_adaptation decision{};
    decision.struct_size=sizeof(decision);
    const unsigned iterations=50000;
    for (unsigned i=0;i<iterations;++i) {
        s.generation=i+1; s.now_tick=i+1;
        s.cpu_pressure=(i%10==0)?900:100;
        s.queue_pressure=(i%100==0)?500:0;
        assert(api->reconcile(host,&s,&decision)==PLF_OK);
        assert(decision.budget.worker_limit>=1 &&
               decision.budget.worker_limit<=2);
        assert(decision.budget.max_pending>=1 &&
               decision.budget.max_pending<=8);
        if (i%5000==0) {
            plp_runtime_snapshot snap{};
            snap.struct_size=sizeof(snap);
            assert(api->snapshot(host,&snap)==PLF_OK);
            assert(snap.controller.live_foundation_workers==0);
        }
    }
    plp_runtime_snapshot snap{}; snap.struct_size=sizeof(snap);
    assert(api->snapshot(host,&snap)==PLF_OK &&
           snap.resource_observations==iterations &&
           snap.controller.live_foundation_workers==0 &&
           snap.rejected_events==0);
    assert(api->destroy_checked(&host,1000)==PLF_OK);
    std::printf("Platform Runtime %u event-driven reconciliations PASS\\n",iterations);
}
