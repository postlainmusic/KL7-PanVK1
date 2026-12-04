#include "controllers/master/postlain_controller.h"
#include "controllers/capability/postlain_capability.h"
#include "controllers/policy/postlain_policy.h"
#include "controllers/resource/postlain_resource.h"
#include <algorithm>
#include <chrono>
#include <cstdint>
#include <cstdio>
#include <vector>
static plf_string_view view(const char* s) { return {s,4}; }
template<class F> void measure(const char* name, F op) {
    using clock=std::chrono::steady_clock;
    std::vector<double> samples;
    samples.reserve(9);
    uint64_t checksum=0;
    for(int batch=0;batch<9;++batch) {
        const auto begin=clock::now();
        for(int i=0;i<100000;++i) checksum+=op();
        const auto end=clock::now();
        samples.push_back(std::chrono::duration<double,std::nano>(end-begin).count()/100000.);
    }
    std::sort(samples.begin(),samples.end());
    std::printf("%s ns/decision min %.1f median %.1f max %.1f checksum %llu\n",
        name,samples.front(),samples[4],samples.back(),
        static_cast<unsigned long long>(checksum));
}
template<class F> void sampled_latency(const char* name, F op) {
    using clock=std::chrono::steady_clock;
    std::vector<std::uint64_t> times;
    times.reserve(50000);
    std::uint64_t checksum=0;
    for (int i=0;i<50000;++i) {
        const auto begin=clock::now();
        checksum+=op();
        const auto end=clock::now();
        times.push_back(static_cast<std::uint64_t>(
            std::chrono::duration_cast<std::chrono::nanoseconds>(end-begin).count()));
    }
    std::sort(times.begin(),times.end());
    std::printf("%s sampled latency ns p50 %llu p99 %llu max %llu checksum %llu (includes clock overhead)\n",
        name,
        static_cast<unsigned long long>(times[times.size()/2]),
        static_cast<unsigned long long>(times[(times.size()*99)/100]),
        static_cast<unsigned long long>(times.back()),
        static_cast<unsigned long long>(checksum));
}
int main() {
    plc_capability_result cap{sizeof(plc_capability_result),0,0,0,0};
    measure("capability",[&](){ return static_cast<uint64_t>(
        plc_capability_evaluate(0xff,0x3,&cap)==PLF_OK && cap.supported); });
    plc_policy_request request{};
    request.struct_size=sizeof(request); request.safety_allowed=1; request.default_enabled=1;
    plc_policy_decision policy{sizeof(plc_policy_decision),0,0};
    measure("policy",[&](){ return static_cast<uint64_t>(
        plc_policy_choose(&request,&policy)==PLF_OK && policy.enabled); });
    plc_resource_budget_request r{};
    r.struct_size=sizeof(r); r.max_workers=4; r.max_pending=256;
    r.policy=request; r.foreground=1;
    plc_resource_budget_decision d{}; d.struct_size=sizeof(d);
    measure("budget",[&](){ return static_cast<uint64_t>(
        plc_resource_budget_evaluate(&r,&d)==PLF_OK && d.eligible); });
    const auto* api=plc_get_api(1,1);
    plc_controller* c=nullptr;
    if(!api || api->create(0,&c)!=PLF_OK) return 1;
    plm_module_descriptor module{};
    module.struct_size=sizeof(module); module.contract_major=1;
    module.module_id=view("test"); module.module_version.major=1;
    if(api->register_module(c,&module)!=PLF_OK) return 2;
    plm_module_state state=PLM_FAILED;
    measure("registry",[&](){ return static_cast<uint64_t>(
        api->get_state(c,view("test"),&state)==PLF_OK && state==PLM_REGISTERED); });
    plc_controller_snapshot snapshot{};
    snapshot.struct_size=sizeof(snapshot);
    measure("snapshot",[&](){ return static_cast<uint64_t>(
        api->snapshot(c,&snapshot)==PLF_OK && snapshot.live_foundation_workers==0); });
    plc_controller_observation observed{};
    observed.struct_size=sizeof(observed); observed.generation=1; observed.now_tick=1;
    observed.foreground=1; observed.max_workers=4; observed.max_pending=128;
    observed.feedback_alpha=500; observed.enable_below=300; observed.disable_above=800;
    observed.policy.struct_size=sizeof(observed.policy);
    observed.policy.safety_allowed=1; observed.policy.default_enabled=1;
    plc_controller_adaptation adapted{};
    adapted.struct_size=sizeof(adapted);
    if(api->reconcile(c,&observed,&adapted)!=PLF_OK) return 3;
    measure("reconcile_cached",[&](){ return static_cast<uint64_t>(
        api->reconcile(c,&observed,&adapted)==PLF_OK && adapted.applied==0); });
    measure("reconcile_fresh",[&](){
        ++observed.generation;
        ++observed.now_tick;
        return static_cast<uint64_t>(api->reconcile(c,&observed,&adapted)==PLF_OK);
    });
    sampled_latency("policy",[&](){ return static_cast<uint64_t>(
        plc_policy_choose(&request,&policy)==PLF_OK && policy.enabled); });
    sampled_latency("registry",[&](){ return static_cast<uint64_t>(
        api->get_state(c,view("test"),&state)==PLF_OK && state==PLM_REGISTERED); });
    sampled_latency("snapshot",[&](){ return static_cast<uint64_t>(
        api->snapshot(c,&snapshot)==PLF_OK && snapshot.live_foundation_workers==0); });
    sampled_latency("reconcile_fresh",[&](){
        ++observed.generation;
        ++observed.now_tick;
        return static_cast<uint64_t>(api->reconcile(c,&observed,&adapted)==PLF_OK);
    });
    api->destroy(c);
}
